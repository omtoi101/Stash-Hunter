package com.stashhunter.stashhunter.modules;

import com.stashhunter.stashhunter.StashHunter;
import com.stashhunter.stashhunter.baritone.BaritoneBridge;
import com.stashhunter.stashhunter.looter.CombatDamage;
import com.stashhunter.stashhunter.looter.InvItem;
import com.stashhunter.stashhunter.looter.InventoryView;
import com.stashhunter.stashhunter.looter.LootActions;
import com.stashhunter.stashhunter.looter.LootArea;
import com.stashhunter.stashhunter.looter.LootDecision;
import com.stashhunter.stashhunter.looter.LootDecision.LootAction;
import com.stashhunter.stashhunter.looter.LootFilter;
import com.stashhunter.stashhunter.looter.LootInventory;
import com.stashhunter.stashhunter.looter.LootLedger;
import com.stashhunter.stashhunter.looter.LootMode;
import com.stashhunter.stashhunter.looter.LootObservation;
import com.stashhunter.stashhunter.looter.LootSummary;
import com.stashhunter.stashhunter.looter.LootTarget;
import com.stashhunter.stashhunter.looter.PackPlanner;
import com.stashhunter.stashhunter.looter.TargetOrder;
import com.stashhunter.stashhunter.utils.ContainerReader;
import com.stashhunter.stashhunter.utils.DiscordWebhook;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.friends.Friends;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundDamageEventPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EnderChestBlock;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;

/*
    Idee aus PathSeeker (StorageLooter), kein Code übernommen.

    Loots a found stash: breaks its shulker boxes and picks them up, takes wanted items out of the
    containers, packs loose loot into empty shulker boxes and puts every filled shulker box into the
    ender chest right away. Only what came in during this run is packed or stored; armor, offhand and
    own items stay put. Each tick one LootObservation goes into LootDecision.next; a new step starts
    only while LootActions is idle, but pause and abort are checked every tick.
*/
public class StorageLooter extends Module {
    private static StorageLooter instance;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<LootMode> lootMode = sgGeneral.add(new EnumSetting.Builder<LootMode>()
        .name("loot-mode")
        .description("WHITELIST: only take items from loot-list. BLACKLIST: take everything except items from ignore-list.")
        .defaultValue(LootMode.WHITELIST)
        .build()
    );

    private final Setting<List<Item>> lootList = sgGeneral.add(new ItemListSetting.Builder()
        .name("loot-list")
        .description("Items taken in whitelist mode.")
        .defaultValue(items(LootFilter.DEFAULT_LOOT_LIST))
        .visible(() -> lootMode.get() == LootMode.WHITELIST)
        .build()
    );

    private final Setting<List<Item>> ignoreList = sgGeneral.add(new ItemListSetting.Builder()
        .name("ignore-list")
        .description("Items left behind in blacklist mode.")
        .defaultValue(items(LootFilter.DEFAULT_IGNORE_LIST))
        .visible(() -> lootMode.get() == LootMode.BLACKLIST)
        .build()
    );

    private final Setting<Integer> lootRadius = sgGeneral.add(new IntSetting.Builder()
        .name("loot-radius")
        .description("Without a stash found this session nearby, all containers within this many blocks are looted.")
        .defaultValue(32)
        .range(4, 128)
        .sliderRange(4, 128)
        .build()
    );

    private final Setting<Integer> actionDelay = sgGeneral.add(new IntSetting.Builder()
        .name("action-delay")
        .description("Ticks between two inventory clicks, opens, placements or breaks. Too fast gets you kicked by anti-cheats.")
        .defaultValue(4)
        .range(1, 40)
        .sliderRange(1, 40)
        .build()
    );

    private final Setting<Boolean> useBaritone = sgGeneral.add(new BoolSetting.Builder()
        .name("use-baritone")
        .description("Walk to containers and drops with Baritone. Off (or without Baritone): you walk, the looter waits.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> pickupEnderChest = sgGeneral.add(new BoolSetting.Builder()
        .name("pickup-ender-chest")
        .description("Mine an ender chest the looter set down again afterwards - only with a silk touch pickaxe in the hotbar.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> playerPauseRadius = sgGeneral.add(new IntSetting.Builder()
        .name("player-pause-radius")
        .description("Pause when a player who isn't a Meteor friend comes this close.")
        .defaultValue(64)
        .range(16, 256)
        .sliderRange(16, 256)
        .build()
    );

    private final Setting<Boolean> notifyDiscord = sgGeneral.add(new BoolSetting.Builder()
        .name("notify-discord")
        .description("Also send pause, stop, abort and finish messages to the Discord webhook.")
        .defaultValue(false)
        .build()
    );

    // Session (cleared on disconnect): containers emptied or given up.
    private final Set<BlockPos> handled = new HashSet<>();
    // Packing shulker boxes a pause left standing, now targets: breaking them empties no stash container.
    private final Set<BlockPos> packingShulkers = new HashSet<>();

    // The run; kept over a pause, dropped on stop, finish and abort.
    private LootLedger ledger;
    private List<LootTarget> targets;
    private LootSummary summary;
    private String runDimension;
    private BlockPos areaCenter;
    private boolean enderChestFull;
    private BlockPos placedEnderChest; // the ender chest this run set down, found again once out of reach

    private boolean running;
    private volatile boolean combatHit; // set from the network thread
    private BlockPos lastWaitTarget;

    private final LootActions actions = new LootActions(new LootActions.Settings() {
        @Override public int delay() { return actionDelay.get(); }
        @Override public boolean baritone() { return StorageLooter.this.baritone(); }
        @Override public boolean pickupEnderChest() { return pickupEnderChest.get(); }
    }, new LootActions.Listener() {
        @Override public void taken(String itemId, int count) {
            if (summary != null) summary.taken(itemId, count);
        }

        @Override public void handled(BlockPos pos, BlockPos pair, boolean looted) {
            handled.add(pos);
            if (pair != null) handled.add(pair);
            if (looted && summary != null && !packingShulkers.remove(pos)) summary.containerEmptied();
        }

        @Override public void shulkerStored() {
            if (summary != null) summary.shulkerStored();
        }

        @Override public void enderChestFull() {
            enderChestFull = true;
        }

        @Override public void enderChestPlaced(BlockPos pos) {
            placedEnderChest = pos;
        }

        @Override public void pause(String reason) {
            end(LootAction.PAUSE, reason, null);
        }

        @Override public void warn(String message) {
            warning("%s", message);
        }
    });

    public StorageLooter() {
        super(StashHunter.CATEGORY, "storage-looter",
            "Loots a found stash into shulker boxes and your ender chest. Start near the stash, or with .sh loot.");
        instance = this;
        MeteorClient.EVENT_BUS.subscribe(new SessionListener());
    }

    /** True while a loot run is active (not paused); chest-index pauses its auto-open meanwhile. */
    public static boolean isRunning() {
        return instance != null && instance.running;
    }

    @Override
    public void onActivate() {
        startOrResume();
    }

    @Override
    public void onDeactivate() {
        if (!running) return;
        // Turned off by hand: like a pause, progress stays.
        running = false;
        actions.cancel();
        String line = "Paused - resume with .sh loot.";
        info("%s", line + leftShulkerNote(line));
    }

    /** Starts a new run, or resumes the paused one in this dimension. Refusals turn the module off. */
    public void startOrResume() {
        if (mc.player == null || mc.level == null) {
            refuse("Join a world first.");
            return;
        }
        if (running) {
            info("Already looting.");
            return;
        }
        if (strangerNear()) {
            refuse("A player is nearby - not starting.");
            return;
        }
        if (!enderChestAvailable()) {
            refuse("No ender chest - put one in your inventory or stand next to one.");
            return;
        }
        if (!mc.player.containerMenu.getCarried().isEmpty()) {
            refuse("Put down the item on your cursor first.");
            return;
        }
        String dimension = ChestIndexer.currentDimension();
        if (ledger != null && dimension.equals(runDimension)) {
            BlockPos placed = actions.takePlacedShulker();
            if (placed != null) {
                // The packing shulker box the pause left standing: broken and picked up like a stash shulker.
                targets = new ArrayList<>(targets);
                targets.removeIf(t -> t.pos().equals(placed));
                targets.add(new LootTarget(placed, null, true));
                handled.remove(placed);
                packingShulkers.add(placed);
            }
            actions.resumeLeftDrop(); // a shulker box left on the ground is picked up before the next decision
            info("Resuming: %d containers left.", TargetOrder.order(mc.player.blockPosition(), targets, handled).size());
        } else {
            List<LootTarget> found = findTargets();
            if (found.isEmpty()) {
                refuse("No containers within " + lootRadius.get() + " blocks.");
                return;
            }
            targets = found;
            ledger = new LootLedger(LootInventory.forLedger(InventoryView.read(mc.player.getInventory())));
            summary = new LootSummary();
            runDimension = dimension;
            areaCenter = LootArea.center(found);
            enderChestFull = false;
            placedEnderChest = null;
            packingShulkers.clear();
            actions.reset();
            info("Looting %d containers around %s.", found.size(), xyz(areaCenter));
        }
        running = true;
        combatHit = false;
        lastWaitTarget = null;
    }

    private void refuse(String message) {
        warning("%s", message);
        if (isActive()) toggle();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!running || mc.player == null || mc.level == null) return;
        boolean dead = !mc.player.isAlive() || mc.player.isDeadOrDying();
        boolean dimensionChanged = !Objects.equals(ChestIndexer.currentDimension(), runDimension);
        boolean stranger = strangerNear();
        boolean combat = combatHit;
        combatHit = false;

        Inventory inventory = mc.player.getInventory();
        if (actions.busy() || mc.player.containerMenu != mc.player.inventoryMenu || !mc.player.containerMenu.getCarried().isEmpty()) {
            // Mid-action (or something is open or carried): only pause and abort are decided now.
            LootDecision.Decision d = LootDecision.next(new LootObservation(dead, dimensionChanged, false, stranger, combat,
                false, false, null, false, false, false, false, List.of(), false, false));
            if (d.action() == LootAction.ABORT || d.action() == LootAction.PAUSE) end(d.action(), d.reason(), null);
            else actions.tick();
            return;
        }

        // One complete snapshot per tick, after the last click's rest, nothing on the cursor.
        List<InvItem> all = InventoryView.read(inventory);
        List<InvItem> inv = LootInventory.forLedger(all);
        List<Integer> toStore = PackPlanner.shulkersToStore(inv, ledger);
        List<Integer> toPack = PackPlanner.slotsToPack(inv, ledger);
        OptionalInt packing = PackPlanner.packingShulker(inv, ledger);
        boolean baritone = baritone();
        BlockPos enderChest = toStore.isEmpty() ? null : nearestEnderChest(baritone);
        if (enderChest == null && !toStore.isEmpty()) enderChest = knownEnderChest(); // may be past the search range by now
        boolean enderChestUsable = InventoryView.find(inventory, LootInventory.ENDER_CHEST) >= 0
            || (enderChest != null && (baritone || mc.player.isWithinBlockInteractionRange(enderChest, 0)));
        List<LootTarget> order = TargetOrder.order(mc.player.blockPosition(), liveTargets(), handled);
        boolean nextInReach = !order.isEmpty() && reachable(order.get(0), baritone);

        LootDecision.Decision d = LootDecision.next(new LootObservation(dead, dimensionChanged, false, stranger, combat,
            !toStore.isEmpty(), enderChestUsable, enderChestUsable ? null : enderChest, enderChestFull, PackPlanner.inventoryFull(all),
            packing.isPresent() && !toPack.isEmpty(), !toPack.isEmpty(), order, nextInReach, baritone));

        // Any other step in between: a later wait for the same block (the ender chest) is told again.
        if (d.action() != LootAction.WAIT) lastWaitTarget = null;
        switch (d.action()) {
            case ABORT, PAUSE, STOP, FINISH -> end(d.action(), d.reason(), inv);
            case STORE -> actions.store(toStore, enderChest);
            case PACK -> actions.pack(packing.getAsInt(), toPack);
            case BREAK_SHULKER -> actions.breakShulker(d.target());
            case LOOT_CONTAINER -> actions.lootContainer(d.target(), wantedFilter());
            case WALK -> actions.walk(d.target().pos());
            case WAIT -> {
                if (!d.target().pos().equals(lastWaitTarget)) {
                    lastWaitTarget = d.target().pos();
                    info("%s", d.reason());
                }
            }
        }
    }

    /** Ends the run with a chat line (and Discord); pause keeps ledger, targets and handled containers. */
    private void end(LootAction action, String reason, List<InvItem> inventory) {
        if (!running) return;
        running = false;
        actions.cancel();
        String line = switch (action) {
            case PAUSE -> "Paused: " + reason + (reason.contains(".sh loot") ? "." : " - resume with .sh loot.");
            case STOP -> "Stopped: " + reason + ".";
            case ABORT -> "Aborted: " + reason + ".";
            default -> "Finished: nothing left to loot.";
        };
        line += leftShulkerNote(line);
        List<String> lines = new ArrayList<>();
        lines.add(line);
        if (action == LootAction.STOP || action == LootAction.FINISH) {
            if (inventory != null) summary.leftInInventory(LootInventory.leftoverStacks(inventory, ledger));
            lines.addAll(summary.lines());
        }
        if (mc.player != null) {
            if (action == LootAction.FINISH) info("%s", line);
            else warning("%s", line);
            for (int i = 1; i < lines.size(); i++) info("%s", lines.get(i));
        }
        if (notifyDiscord.get()) {
            lines.set(0, "Storage looter - " + line + " Area: " + xyz(areaCenter));
            DiscordWebhook.sendMessage(String.join("\n", lines), null);
        }
        if (action != LootAction.PAUSE) {
            ledger = null;
            targets = null;
            summary = null;
            placedEnderChest = null;
        }
        if (isActive()) toggle();
    }

    // " A shulker box is still at x, y, z." when the stopped action left one in the world and the line doesn't name it.
    private String leftShulkerNote(String line) {
        BlockPos left = actions.leftShulker();
        return left == null || line.contains(xyz(left)) ? "" : " A shulker box is still at " + xyz(left) + ".";
    }

    @EventHandler
    private void onPacket(PacketEvent.Receive event) {
        if (!running || !(event.packet instanceof ClientboundDamageEventPacket packet)) return;
        if (mc.player == null || packet.entityId() != mc.player.getId()) return;
        String type = packet.sourceType().unwrapKey().map(key -> key.identifier().toString()).orElse(null);
        // sourceCauseId is -1 without a causing entity.
        if (CombatDamage.pauses(type, packet.sourceCauseId() >= 0)) combatHit = true;
    }

    // Subscribed for good: a disconnect clears the session's handled containers also while the module is off.
    private final class SessionListener {
        // Before Modules.onGameLeft, which would call onDeactivate (a pause) on the still active module:
        // this way the run aborts with chat and Discord, and the module is off before Meteor saves it.
        @EventHandler(priority = EventPriority.HIGHEST)
        private void onGameLeft(GameLeftEvent event) {
            end(LootAction.ABORT, "Disconnected", null);
            ledger = null;
            targets = null;
            summary = null;
            placedEnderChest = null;
            handled.clear();
        }
    }

    // ---- observation helpers ----

    private boolean baritone() {
        return useBaritone.get() && BaritoneBridge.isModLoaded();
    }

    private boolean strangerNear() {
        double radius = playerPauseRadius.get();
        for (Player player : mc.level.players()) {
            if (player == mc.player || Friends.get().isFriend(player)) continue;
            if (player.distanceTo(mc.player) <= radius) return true;
        }
        return false;
    }

    private boolean enderChestAvailable() {
        if (InventoryView.find(mc.player.getInventory(), LootInventory.ENDER_CHEST) >= 0) return true;
        BlockPos block = nearestEnderChest(baritone());
        return block != null && (baritone() || mc.player.isWithinBlockInteractionRange(block, 0));
    }

    /** Nearest ender chest block: within loot-radius with Baritone, else within reach. */
    private BlockPos nearestEnderChest(boolean baritone) {
        int radius = baritone ? lootRadius.get() : (int) Math.ceil(mc.player.blockInteractionRange()) + 1;
        return LootArea.nearestEnderChest(mc.player.blockPosition(), radius);
    }

    /** The ender chest this run set down while it may still stand there (an unloaded chunk can't tell), else null. */
    private BlockPos knownEnderChest() {
        if (placedEnderChest == null) return null;
        if (mc.level.isLoaded(placedEnderChest) && !(mc.level.getBlockState(placedEnderChest).getBlock() instanceof EnderChestBlock)) return null;
        return placedEnderChest;
    }

    /** Containers of the nearest stash found this session, else all within loot-radius. Ender chests never. */
    private List<LootTarget> findTargets() {
        BlockPos feet = mc.player.blockPosition();
        StashHunterModule hunter = Modules.get().get(StashHunterModule.class);
        Optional<Set<BlockPos>> stash = hunter == null ? Optional.empty()
            : hunter.nearestFoundStash(PlayerUtils.getDimension(), feet, lootRadius.get());
        return LootArea.targets(stash, feet, lootRadius.get());
    }

    /** Targets whose block still is a container; broken ones count as handled. */
    private List<LootTarget> liveTargets() {
        List<LootTarget> out = new ArrayList<>();
        for (LootTarget t : targets) {
            if (mc.level.isLoaded(t.pos()) && !ContainerReader.isIndexable(mc.level.getBlockState(t.pos()))) {
                handled.add(t.pos());
                continue;
            }
            out.add(t);
        }
        return out;
    }

    // Without Baritone a stash shulker is only broken from at most 2 blocks away, so its drop lands in reach.
    private boolean reachable(LootTarget target, boolean baritone) {
        if (!mc.player.isWithinBlockInteractionRange(target.pos(), 0)) return false;
        if (!target.shulker() || baritone) return true;
        BlockPos feet = mc.player.blockPosition();
        return Math.abs(feet.getX() - target.pos().getX()) <= 2 && Math.abs(feet.getZ() - target.pos().getZ()) <= 2;
    }

    // Ender chests are never taken: the looter's own one must not mix with loot.
    private Predicate<ItemStack> wantedFilter() {
        LootMode mode = lootMode.get();
        Set<String> loot = ids(lootList.get());
        Set<String> ignore = ids(ignoreList.get());
        return stack -> {
            String id = InventoryView.id(stack);
            return !id.equals(LootInventory.ENDER_CHEST) && LootFilter.wanted(id, mode, loot, ignore);
        };
    }

    private static Set<String> ids(List<Item> items) {
        Set<String> out = new HashSet<>();
        for (Item item : items) out.add(BuiltInRegistries.ITEM.getKey(item).toString());
        return out;
    }

    // Unknown ids (e.g. renamed items) are skipped.
    private static Item[] items(List<String> ids) {
        return ids.stream().map(Identifier::tryParse).filter(Objects::nonNull)
            .filter(BuiltInRegistries.ITEM::containsKey).map(BuiltInRegistries.ITEM::getValue).toArray(Item[]::new);
    }

    private static String xyz(BlockPos pos) {
        return pos == null ? "?" : pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }
}
