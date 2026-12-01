package com.stashhunter.stashhunter.looter;

import static meteordevelopment.meteorclient.MeteorClient.mc;

import com.stashhunter.stashhunter.baritone.BaritoneBridge;
import com.stashhunter.stashhunter.utils.ChestIndex;
import com.stashhunter.stashhunter.utils.ChestIndexStore;
import com.stashhunter.stashhunter.utils.ContainerReader;
import com.stashhunter.stashhunter.utils.OpenTracker;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The storage looter's multi-step actions (walk, break a stash shulker, loot a container, pack,
 * store), one at a time. Each action is a queue of steps; every inventory click and every
 * open/place/break start is followed by at least action-delay ticks of rest. A failing step
 * undoes what it changed (open menu, tool or hotbar swap, Baritone goal) and asks for a pause.
 * Client thread only.
 */
public final class LootActions {
    /** What the actions report back to the module. */
    public interface Listener {
        void taken(String itemId, int count);

        /** The container is done for this session; looted: it was emptied (or broken and picked up). */
        void handled(BlockPos pos, BlockPos pair, boolean looted);

        void shulkerStored();

        void enderChestFull();

        /** An ender chest from the inventory now stands at pos. */
        void enderChestPlaced(BlockPos pos);

        void pause(String reason);

        void warn(String message);
    }

    public interface Settings {
        int delay();

        boolean baritone();

        boolean pickupEnderChest();
    }

    private enum R { WAIT, NEXT, ACTED, DONE_ACTED }

    private interface Step {
        R run();
    }

    private static final int OPEN_TIMEOUT = 40;
    private static final int PLACE_TIMEOUT = 40;
    private static final int BREAK_TIMEOUT = 400;
    private static final int DROP_APPEAR = 60;
    private static final int DROP_TIMEOUT = 200;
    private static final int WALK_TIMEOUT = 20 * 180;
    private static final int DROP_RADIUS = 3;
    // Item entities are tracked much further out; closer than this a drop that isn't there is gone.
    private static final int GONE_DISTANCE = 16;

    private final Settings settings;
    private final Listener listener;
    private final Deque<Step> steps = new ArrayDeque<>();
    private final OpenTracker<AbstractContainerMenu> opener = new OpenTracker<>(OPEN_TIMEOUT);
    private final Set<BlockPos> badSpots = new HashSet<>();
    private int tick;
    private int cooldown;

    // What cleanup() undoes.
    private AbstractContainerMenu menu;
    private int swappedSlot = -1;
    private int swappedHotbar = -1;
    private boolean toolSwapped;
    private boolean walking;

    // What a stopped action left in the world, taken over by the resume.
    private BlockPos packSpot; // the running pack's spot, from its place click until the box is broken again
    private BlockPos placedShulker; // a packing shulker box that may still stand there
    private final Deque<Step> leftDrop = new ArrayDeque<>(); // a broken shulker box's pickup and the steps after it

    public LootActions(Settings settings, Listener listener) {
        this.settings = settings;
        this.listener = listener;
    }

    /** True while an action runs or the rest after its last click hasn't passed yet. */
    public boolean busy() {
        return !steps.isEmpty() || cooldown > 0;
    }

    public void tick() {
        tick++;
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        for (int guard = 0; guard < 8 && !steps.isEmpty(); guard++) {
            Step step = steps.peek();
            R r = step.run();
            if (steps.peek() != step) return; // the step ended or failed the action
            switch (r) {
                case WAIT -> {
                    return;
                }
                case ACTED -> {
                    cooldown = settings.delay();
                    return;
                }
                case DONE_ACTED -> {
                    steps.poll();
                    cooldown = settings.delay();
                    return;
                }
                case NEXT -> steps.poll();
            }
        }
    }

    /**
     * Stops the running action and undoes its open menu, tool/hotbar swap and Baritone goal. A
     * shulker box it leaves in the world is kept for {@link #leftShulker()} and the resume.
     */
    public void cancel() {
        noteLeftovers();
        cleanup();
        steps.clear();
        cooldown = 0;
    }

    /** Forgets spots a placement failed on and shulker boxes left by the last run (new run). */
    public void reset() {
        cancel();
        badSpots.clear();
        placedShulker = null;
        leftDrop.clear();
    }

    /**
     * Where a shulker box the stopped action left in the world is: the packing shulker box it set
     * down, or a broken one whose drop isn't in the inventory yet. Null if there is none.
     */
    public BlockPos leftShulker() {
        if (placedShulker != null && shulkerBlockAt(placedShulker)) return placedShulker;
        Pickup pickup = leftPickup();
        return pickup == null ? null : pickup.where();
    }

    /** On resume: the packing shulker box the stopped action left standing (to break again), once; null if none. */
    public BlockPos takePlacedShulker() {
        BlockPos pos = placedShulker;
        placedShulker = null;
        return pos != null && shulkerBlockAt(pos) ? pos : null;
    }

    /** On resume: picks up the shulker box drop the stopped action left behind, before anything else. */
    public void resumeLeftDrop() {
        Pickup pickup = leftPickup();
        if (pickup == null) return;
        pickup.resume();
        if (settings.baritone() && !inReach(pickup.at)) steps.add(new Walk(pickup.at));
        steps.addAll(leftDrop);
        leftDrop.clear();
    }

    private Pickup leftPickup() {
        for (Step step : leftDrop) {
            if (step instanceof Pickup pickup) return pickup;
        }
        return null;
    }

    // Before a stop: remembers a packing shulker box that may stand at its spot, and a broken shulker
    // box whose drop isn't picked up yet (with the steps that still follow its pickup).
    private void noteLeftovers() {
        if (packSpot != null) placedShulker = packSpot;
        packSpot = null;
        if (mc.level == null || mc.player == null) return;
        for (Step step : steps) {
            if (step instanceof Pickup pickup && pickup.recover && pickup.armed && !pickup.picked() && !shulkerBlockAt(pickup.at)) {
                leftDrop.clear();
                for (Step s : steps) {
                    if (!(s instanceof Walk)) leftDrop.add(s); // the resume walks there itself
                }
                return;
            }
        }
    }

    private static boolean shulkerBlockAt(BlockPos pos) {
        return mc.level != null && mc.level.getBlockState(pos).getBlock() instanceof ShulkerBoxBlock;
    }

    // ---- actions ----

    public void walk(BlockPos target) {
        steps.add(new Walk(target));
    }

    public void breakShulker(LootTarget target) {
        BlockPos pos = target.pos();
        Pickup pickup = new Pickup(pos, InventoryView::isShulker, () -> LootInventory.shulkers(inventory()), "Shulker box", true);
        steps.add(new Break(pos, () -> ToolChoice.forShulker(hotbar()), false, pickup::arm));
        steps.add(() -> {
            deleteFromIndex(pos);
            return R.NEXT;
        });
        steps.add(pickup);
        // Done only once its drop is in the inventory; a stop before that keeps the pickup for the resume.
        steps.add(() -> {
            listener.handled(pos, null, true);
            return R.NEXT;
        });
    }

    public void lootContainer(LootTarget target, Predicate<ItemStack> wanted) {
        BlockPos pos = target.pos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock && ChestBlock.isChestBlockedAt(mc.level, pos)) {
            skip(target, "The chest at " + xyz(pos) + " is blocked from above - skipping it.");
            return;
        }
        Take take = new Take(pos, wanted);
        BlockPos[] pair = {target.pair()};
        steps.add(new Open(pos, () -> skip(target, "Could not open the container at " + xyz(pos) + " - skipping it.")));
        steps.add(take);
        steps.add(() -> {
            record(pos, pair);
            return R.NEXT;
        });
        steps.add(this::close);
        steps.add(() -> {
            // Inventory full: the container stays undone and gets opened again after packing.
            if (!take.full) listener.handled(pos, pair[0], true);
            return R.NEXT;
        });
    }

    public void pack(int shulkerSlot, List<Integer> slots) {
        Optional<BlockPos> found = findSpot();
        if (found.isEmpty()) {
            fail("No free spot to set down a shulker box - move to open ground, then .sh loot");
            return;
        }
        BlockPos spot = found.get();
        int[] hotbarSlot = {-1};
        steps.add(toHotbar(shulkerSlot, hotbarSlot));
        steps.add(() -> {
            packSpot = spot; // from the place click on, a stop may leave the box standing there
            return R.NEXT;
        });
        steps.add(new Place(spot, hotbarSlot, s -> s.getBlock() instanceof ShulkerBoxBlock, "shulker box"));
        steps.add(this::undoSwap);
        steps.add(new Open(spot, () -> fail("Could not open the shulker box at " + xyz(spot))));
        steps.add(new Put(slots, () -> {}, () -> {}));
        steps.add(this::close);
        Pickup pickup = new Pickup(spot, InventoryView::isShulker, () -> LootInventory.shulkers(inventory()), "Shulker box", true);
        steps.add(new Break(spot, () -> ToolChoice.forShulker(hotbar()), false, pickup::arm));
        steps.add(() -> {
            packSpot = null; // broken: from here on a stop leaves its drop (kept with the pickup), not the box
            deleteFromIndex(spot); // chest-index may have read it while it stood
            return R.NEXT;
        });
        steps.add(pickup);
    }

    /**
     * Puts these shulker boxes into an ender chest: the block in reach, else one set down from the
     * inventory, else (Baritone) the block further away.
     */
    public void store(List<Integer> slots, BlockPos enderChestBlock) {
        BlockPos chest;
        boolean placed = false;
        int itemSlot = InventoryView.find(mc.player.getInventory(), LootInventory.ENDER_CHEST);
        if (enderChestBlock != null && inReach(enderChestBlock)) {
            chest = enderChestBlock;
        } else if (itemSlot >= 0) {
            Optional<BlockPos> found = findSpot();
            if (found.isEmpty()) {
                fail("No free spot to set down the ender chest - move to open ground, then .sh loot");
                return;
            }
            BlockPos spot = found.get();
            chest = spot;
            placed = true;
            int[] hotbarSlot = {-1};
            steps.add(toHotbar(itemSlot, hotbarSlot));
            steps.add(new Place(chest, hotbarSlot, s -> s.getBlock() instanceof EnderChestBlock, "ender chest"));
            steps.add(() -> {
                listener.enderChestPlaced(spot); // the next stores find it again, also out of reach
                return R.NEXT;
            });
            steps.add(this::undoSwap);
        } else if (enderChestBlock != null && settings.baritone()) {
            chest = enderChestBlock;
            steps.add(new Walk(chest));
        } else {
            fail("No ender chest");
            return;
        }
        BlockPos at = chest;
        steps.add(new Open(at, () -> fail("Could not open the ender chest at " + xyz(at))));
        steps.add(new Put(slots, listener::enderChestFull, listener::shulkerStored));
        steps.add(this::close);
        if (placed && settings.pickupEnderChest()) {
            // Only with a silk touch pickaxe: without it the ender chest breaks into obsidian.
            Pickup pickup = new Pickup(at, s -> InventoryView.id(s).equals(LootInventory.ENDER_CHEST),
                () -> LootInventory.count(inventory(), LootInventory.ENDER_CHEST), "Ender chest", false);
            steps.add(new Break(at, () -> ToolChoice.forEnderChest(hotbar()), true, pickup::arm));
            steps.add(pickup);
        }
    }

    // ---- steps ----

    private final class Walk implements Step {
        private final BlockPos target;
        private int start = -1;

        Walk(BlockPos target) {
            this.target = target;
        }

        @Override
        public R run() {
            if (inReach(target)) {
                if (walking) {
                    BaritoneBridge.cancel();
                    walking = false;
                }
                return R.NEXT;
            }
            if (start < 0) {
                if (!BaritoneBridge.startGetToBlock(target)) {
                    fail("Baritone can't walk to " + xyz(target) + " - walk closer, then .sh loot");
                    return R.WAIT;
                }
                walking = true;
                start = tick;
                return R.WAIT;
            }
            if ((tick - start > 10 && !BaritoneBridge.isGoalActive()) || tick - start > WALK_TIMEOUT) {
                fail("Baritone can't reach " + xyz(target) + " - walk closer, then .sh loot");
            }
            return R.WAIT;
        }
    }

    private final class Open implements Step {
        private final BlockPos pos;
        private final Runnable onFail;
        private boolean clicked;

        Open(BlockPos pos, Runnable onFail) {
            this.pos = pos;
            this.onFail = onFail;
        }

        @Override
        public R run() {
            if (!clicked) {
                if (!inReach(pos) || mc.player.containerMenu != mc.player.inventoryMenu) {
                    onFail.run();
                    return R.WAIT;
                }
                opener.clicked(pos, false, tick);
                ContainerReader.click(pos, true);
                clicked = true;
                return R.ACTED;
            }
            AbstractContainerMenu open = mc.player.containerMenu;
            OpenTracker.Opened<AbstractContainerMenu> opened = opener.poll(tick, open, ContainerReader.isStorageMenu(open), open.getStateId());
            if (opened != null) {
                menu = opened.menu();
                return R.NEXT;
            }
            if (!opener.pending()) onFail.run();
            return R.WAIT;
        }
    }

    /** Quick-moves wanted items out of the open container until none is left or the inventory is full. */
    private final class Take implements Step {
        private final BlockPos pos;
        private final Predicate<ItemStack> wanted;
        boolean full;

        Take(BlockPos pos, Predicate<ItemStack> wanted) {
            this.pos = pos;
            this.wanted = wanted;
        }

        @Override
        public R run() {
            AbstractContainerMenu m = menu;
            if (m == null || mc.player.containerMenu != m) {
                // Closed by the server, the player or another mod: interrupted, not emptied. It stays
                // undone and gets opened again after the resume.
                fail("The container at " + xyz(pos) + " was closed before it was emptied");
                return R.WAIT;
            }
            if (!m.getCarried().isEmpty()) return R.WAIT;
            Inventory inventory = mc.player.getInventory();
            for (Slot slot : m.slots) {
                if (slot.container == inventory || !slot.hasItem()) continue;
                ItemStack stack = slot.getItem();
                if (!wanted.test(stack)) continue;
                if (!InventoryView.roomFor(inventory, stack)) {
                    full = true;
                    return R.NEXT;
                }
                String id = InventoryView.id(stack);
                int before = stack.getCount();
                click(m, slot.index, 0, ContainerInput.QUICK_MOVE);
                ItemStack after = slot.getItem();
                int left = after.isEmpty() || !InventoryView.id(after).equals(id) ? 0 : after.getCount();
                if (left >= before) {
                    full = true;
                    return R.DONE_ACTED;
                }
                listener.taken(id, before - left);
                return R.ACTED;
            }
            return R.NEXT;
        }
    }

    /** Quick-moves these inventory slots into the open container; stops when it is full. */
    private final class Put implements Step {
        private final List<Integer> slots;
        private final Runnable onFull;
        private final Runnable onMoved;
        private int next;

        Put(List<Integer> slots, Runnable onFull, Runnable onMoved) {
            this.slots = slots;
            this.onFull = onFull;
            this.onMoved = onMoved;
        }

        @Override
        public R run() {
            AbstractContainerMenu m = menu;
            if (m == null || mc.player.containerMenu != m) return R.NEXT;
            if (!m.getCarried().isEmpty()) return R.WAIT;
            while (next < slots.size()) {
                int id = menuSlot(m, slots.get(next++));
                if (id < 0) continue;
                Slot slot = m.slots.get(id);
                if (!slot.hasItem()) continue;
                int before = slot.getItem().getCount();
                click(m, id, 0, ContainerInput.QUICK_MOVE);
                int left = slot.hasItem() ? slot.getItem().getCount() : 0;
                if (left >= before) {
                    onFull.run();
                    return R.DONE_ACTED;
                }
                onMoved.run();
                return R.ACTED;
            }
            return R.NEXT;
        }
    }

    /** Sets the block from a hotbar slot onto the top face of the block below the spot. */
    private final class Place implements Step {
        private final BlockPos spot;
        private final int[] hotbarSlot;
        private final Predicate<BlockState> placed;
        private final String what;
        private int start = -1;

        Place(BlockPos spot, int[] hotbarSlot, Predicate<BlockState> placed, String what) {
            this.spot = spot;
            this.hotbarSlot = hotbarSlot;
            this.placed = placed;
            this.what = what;
        }

        @Override
        public R run() {
            if (placed.test(mc.level.getBlockState(spot))) return R.NEXT;
            if (start < 0) {
                start = tick;
                int slot = hotbarSlot[0];
                // Clicking the top face makes a shulker box open upwards, into the air above the spot.
                Vec3 hit = new Vec3(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                BlockHitResult result = new BlockHitResult(hit, Direction.UP, spot.below(), false);
                Rotations.rotate(Rotations.getYaw(hit), Rotations.getPitch(hit), () -> {
                    InvUtils.swap(slot, true);
                    BlockUtils.interact(result, InteractionHand.MAIN_HAND, true);
                    InvUtils.swapBack();
                });
                return R.ACTED;
            }
            if (tick - start > PLACE_TIMEOUT) {
                badSpots.add(spot);
                fail("Could not set down the " + what + " at " + xyz(spot) + " - .sh loot tries another spot");
            }
            return R.WAIT;
        }
    }

    /** Mines the block with the chosen hotbar tool (hand if none, unless a tool is required). */
    private final class Break implements Step {
        private final BlockPos pos;
        private final Supplier<OptionalInt> tool;
        private final boolean toolRequired;
        private final Runnable onStart;
        private Block block;
        private int start = -1;

        Break(BlockPos pos, Supplier<OptionalInt> tool, boolean toolRequired, Runnable onStart) {
            this.pos = pos;
            this.tool = tool;
            this.toolRequired = toolRequired;
            this.onStart = onStart;
        }

        @Override
        public R run() {
            BlockState state = mc.level.getBlockState(pos);
            if (start < 0) {
                if (state.isAir()) return R.NEXT;
                OptionalInt slot = tool.get();
                if (toolRequired && slot.isEmpty()) {
                    // Leave it standing: drop this step and the pickup that follows it.
                    steps.poll();
                    steps.poll();
                    return R.WAIT;
                }
                if (!inReach(pos)) {
                    fail("Walk closer to " + xyz(pos));
                    return R.WAIT;
                }
                block = state.getBlock();
                start = tick;
                onStart.run();
                if (slot.isPresent()) {
                    InvUtils.swap(slot.getAsInt(), true);
                    toolSwapped = true;
                }
            } else if (state.getBlock() != block) {
                if (toolSwapped) {
                    InvUtils.swapBack();
                    toolSwapped = false;
                }
                return R.DONE_ACTED;
            }
            if (tick - start > BREAK_TIMEOUT) {
                fail("Could not break the block at " + xyz(pos));
                return R.WAIT;
            }
            Rotations.rotate(Rotations.getYaw(pos), Rotations.getPitch(pos), () -> BlockUtils.breakBlock(pos, true));
            return R.WAIT;
        }
    }

    /**
     * Waits for the broken block's drop to land in the inventory: up to 60 ticks for the item to
     * show up within 3 blocks, Baritone walks to it, and after 200 ticks it is left for the player.
     */
    private final class Pickup implements Step {
        private final BlockPos at;
        private final Predicate<ItemStack> isItem;
        private final IntSupplier count;
        private final String name;
        final boolean recover; // a shulker box: a stop before its pickup keeps this step for the resume
        private int before;
        boolean armed;
        private boolean resumed;
        private BlockPos seen;
        private int start = -1;
        private int lastWalk = -100;
        private boolean walked;

        Pickup(BlockPos at, Predicate<ItemStack> isItem, IntSupplier count, String name, boolean recover) {
            this.at = at;
            this.isItem = isItem;
            this.count = count;
            this.name = name;
            this.recover = recover;
        }

        /** Called when breaking starts: the drop may be picked up on the tick the block breaks. */
        void arm() {
            before = count.getAsInt();
            start = -1;
            armed = true;
        }

        /** Runs again after a pause (same count as before the break); the drop may be gone by now. */
        void resume() {
            start = -1;
            lastWalk = -100;
            walked = false;
            resumed = true;
        }

        boolean picked() {
            return count.getAsInt() > before;
        }

        /** Where the drop was seen last, else the broken block. */
        BlockPos where() {
            return seen != null ? seen : at;
        }

        @Override
        public R run() {
            if (picked()) {
                if (walked) {
                    BaritoneBridge.cancel();
                    walking = false;
                }
                return R.NEXT;
            }
            if (start < 0) start = tick;
            ItemEntity drop = mc.level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(DROP_RADIUS), e -> isItem.test(e.getItem()))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(Vec3.atCenterOf(at)))).orElse(null);
            if (drop != null) seen = drop.blockPosition();
            if (drop != null && settings.baritone() && tick - lastWalk >= 20 && !BaritoneBridge.isGoalActive()) {
                lastWalk = tick;
                if (BaritoneBridge.startGetToBlock(drop.blockPosition())) walking = walked = true;
            }
            int waited = tick - start;
            if (resumed && drop == null && waited > DROP_APPEAR && mc.player.blockPosition().distSqr(at) <= GONE_DISTANCE * GONE_DISTANCE) {
                // Picked up by hand or despawned during the pause: nothing left to pick up here.
                if (walking) {
                    BaritoneBridge.cancel();
                    walking = false;
                }
                listener.warn("No shulker box left on the ground at " + xyz(at) + " - going on.");
                steps.clear();
                return R.WAIT;
            }
            if ((drop == null && waited > DROP_APPEAR) || waited > DROP_TIMEOUT) {
                fail(name + " dropped at " + xyz(drop != null ? drop.blockPosition() : at) + " - pick it up, then .sh loot");
            }
            return R.WAIT;
        }
    }

    /** Moves an inventory slot (9-35) into the hotbar with a swap click; hotbar slots stay as they are. */
    private Step toHotbar(int inventorySlot, int[] hotbarSlot) {
        return () -> {
            if (inventorySlot < 9) {
                hotbarSlot[0] = inventorySlot;
                return R.NEXT;
            }
            if (mc.player.containerMenu != mc.player.inventoryMenu || !mc.player.inventoryMenu.getCarried().isEmpty()) return R.WAIT;
            Inventory inventory = mc.player.getInventory();
            int target = inventory.getSelectedSlot();
            for (int i = 0; i < 9; i++) {
                if (inventory.getItem(i).isEmpty()) {
                    target = i;
                    break;
                }
            }
            swapClick(inventorySlot, target);
            swappedSlot = inventorySlot;
            swappedHotbar = target;
            hotbarSlot[0] = target;
            return R.DONE_ACTED;
        };
    }

    /** Swaps back what toHotbar moved, so the hotbar holds what it held before. */
    private R undoSwap() {
        if (swappedSlot < 0) return R.NEXT;
        if (mc.player.containerMenu != mc.player.inventoryMenu || !mc.player.inventoryMenu.getCarried().isEmpty()) return R.WAIT;
        swapClick(swappedSlot, swappedHotbar);
        swappedSlot = -1;
        return R.DONE_ACTED;
    }

    private R close() {
        if (menu != null && mc.player.containerMenu == menu) mc.player.closeContainer();
        menu = null;
        return R.DONE_ACTED;
    }

    // ---- helpers ----

    private void skip(LootTarget target, String message) {
        listener.warn(message);
        listener.handled(target.pos(), target.pair(), false);
        cleanup();
        steps.clear();
    }

    private void fail(String reason) {
        noteLeftovers();
        cleanup();
        steps.clear();
        cooldown = 0;
        listener.pause(reason);
    }

    private void cleanup() {
        if (walking) {
            BaritoneBridge.cancel();
            walking = false;
        }
        if (mc.gameMode != null && mc.gameMode.isDestroying()) mc.gameMode.stopDestroyBlock();
        if (toolSwapped) {
            InvUtils.swapBack();
            toolSwapped = false;
        }
        opener.clear();
        if (mc.player == null) {
            menu = null;
            swappedSlot = -1;
            return;
        }
        if (menu != null && mc.player.containerMenu == menu) mc.player.closeContainer();
        menu = null;
        if (swappedSlot >= 0 && mc.player.containerMenu == mc.player.inventoryMenu && mc.player.inventoryMenu.getCarried().isEmpty()) {
            swapClick(swappedSlot, swappedHotbar);
        }
        swappedSlot = -1;
    }

    private void record(BlockPos pos, BlockPos[] pair) {
        if (menu == null) return;
        BlockState state = mc.level.getBlockState(pos);
        if (!ContainerReader.isIndexable(state)) return;
        ChestIndex.Entry entry = ContainerReader.read(menu, pos, state, dimension());
        if (entry.pair() != null) pair[0] = new BlockPos(entry.pair().x(), entry.pair().y(), entry.pair().z());
        ChestIndex index = ChestIndexStore.current();
        if (index != null) index.put(entry);
    }

    private void deleteFromIndex(BlockPos pos) {
        ChestIndex index = ChestIndexStore.current();
        if (index != null) index.delete(dimension(), new ChestIndex.Pos(pos.getX(), pos.getY(), pos.getZ()));
    }

    private static String dimension() {
        return mc.level.dimension().identifier().toString();
    }

    private Optional<BlockPos> findSpot() {
        return LootArea.placeSpot(badSpots);
    }

    private static boolean inReach(BlockPos pos) {
        return mc.player.isWithinBlockInteractionRange(pos, 0);
    }

    private static List<InvItem> inventory() {
        return InventoryView.read(mc.player.getInventory());
    }

    private static List<HotbarItem> hotbar() {
        return InventoryView.hotbar(mc.player.getInventory());
    }

    /** The menu slot id showing this player inventory slot, or -1. */
    private static int menuSlot(AbstractContainerMenu m, int inventorySlot) {
        Inventory inventory = mc.player.getInventory();
        for (Slot slot : m.slots) {
            if (slot.container == inventory && slot.getContainerSlot() == inventorySlot) return slot.index;
        }
        return -1;
    }

    private static void swapClick(int inventorySlot, int hotbarSlot) {
        int id = menuSlot(mc.player.inventoryMenu, inventorySlot);
        if (id >= 0) click(mc.player.inventoryMenu, id, hotbarSlot, ContainerInput.SWAP);
    }

    private static void click(AbstractContainerMenu m, int slotId, int button, ContainerInput input) {
        mc.gameMode.handleContainerInput(m.containerId, slotId, button, input, mc.player);
    }

    static String xyz(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
}
