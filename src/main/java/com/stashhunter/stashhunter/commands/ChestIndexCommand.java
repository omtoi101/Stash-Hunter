package com.stashhunter.stashhunter.commands;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.stashhunter.stashhunter.baritone.BaritoneBridge;
import com.stashhunter.stashhunter.modules.ChestIndexer;
import com.stashhunter.stashhunter.gui.ChestIndexScreen;
import com.stashhunter.stashhunter.utils.ChestIndex;
import com.stashhunter.stashhunter.utils.ChestIndexActions;
import com.stashhunter.stashhunter.utils.ChestIndexStore;
import com.stashhunter.stashhunter.utils.DimensionIds;
import com.stashhunter.stashhunter.utils.ServerKey;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.gui.GuiThemes;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.misc.text.RunnableClickEvent;
import meteordevelopment.meteorclient.utils.world.Dimension;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;
import java.util.stream.Collectors;

public class ChestIndexCommand extends Command {
    private static final int MAX_HITS = 10;

    public ChestIndexCommand() {
        super("chest-index", "Searches the containers recorded by the chest-index module.");
    }

    @Override
    public void build(LiteralArgumentBuilder<ClientSuggestionProvider> builder) {
        builder.executes(context -> {
            ChestIndex index = index();
            if (index == null) return SINGLE_SUCCESS;
            info("%d containers indexed on this server (%s). Use .chest-index search <item>, .chest-index shulker <name> or .chest-index gui.",
                index.size(), index.file().getFileName());
            return SINGLE_SUCCESS;
        });

        builder.then(literal("search")
            .then(argument("item", StringArgumentType.greedyString())
                .executes(context -> {
                    ChestIndex index = index();
                    if (index == null) return SINGLE_SUCCESS;
                    String query = StringArgumentType.getString(context, "item");
                    List<ChestIndex.Hit> hits = index.search(query);
                    if (hits.isEmpty()) {
                        info("No indexed container holds \"%s\".", query);
                        return SINGLE_SUCCESS;
                    }
                    highlight(hits.stream().map(ChestIndex.Hit::entry).toList());
                    int total = hits.stream().mapToInt(ChestIndex.Hit::count).sum();
                    info("\"%s\": %d items in %d containers%s:", query, total, hits.size(),
                        hits.size() > MAX_HITS ? " (top " + MAX_HITS + ")" : "");
                    String server = ServerKey.current();
                    for (ChestIndex.Hit hit : hits.subList(0, Math.min(MAX_HITS, hits.size()))) {
                        info(hitLine(hit.count() + " at ", hit.entry(), hit.count() + "x " + query.trim(), server));
                    }
                    return SINGLE_SUCCESS;
                })));

        builder.then(literal("shulker")
            .then(argument("name", StringArgumentType.greedyString())
                .executes(context -> {
                    ChestIndex index = index();
                    if (index == null) return SINGLE_SUCCESS;
                    String query = StringArgumentType.getString(context, "name");
                    List<ChestIndex.NameHit> hits = index.searchShulkerNames(query);
                    if (hits.isEmpty()) {
                        info("No indexed container holds a shulker box named like \"%s\".", query);
                        return SINGLE_SUCCESS;
                    }
                    highlight(hits.stream().map(ChestIndex.NameHit::entry).toList());
                    int total = hits.stream().mapToInt(hit -> hit.shulkers().size()).sum();
                    info("Shulker boxes named \"%s\": %d in %d containers%s:", query, total, hits.size(),
                        hits.size() > MAX_HITS ? " (top " + MAX_HITS + ")" : "");
                    String server = ServerKey.current();
                    for (ChestIndex.NameHit hit : hits.subList(0, Math.min(MAX_HITS, hits.size()))) {
                        String names = hit.shulkers().stream().map(s -> "\"" + s.name() + "\"").collect(Collectors.joining(", "));
                        String label = hit.shulkers().getFirst().name() + (hit.shulkers().size() > 1 ? " +" + (hit.shulkers().size() - 1) : "");
                        info(hitLine(names + " at ", hit.entry(), label, server));
                    }
                    return SINGLE_SUCCESS;
                })));

        builder.then(literal("gui").executes(context -> {
            if (index() == null) return SINGLE_SUCCESS;
            // Opened after the chat screen has closed, which would replace it otherwise.
            Utils.screenToOpen = new ChestIndexScreen(GuiThemes.get());
            return SINGLE_SUCCESS;
        }));

        builder.then(literal("clear").executes(context -> {
            ChestIndex index = index();
            if (index == null) return SINGLE_SUCCESS;
            index.clear();
            Modules.get().get(ChestIndexer.class).resetSession();
            Modules.get().get(ChestIndexer.class).highlight(List.of());
            info("Cleared the chest index of this server.");
            return SINGLE_SUCCESS;
        }));
    }

    private ChestIndex index() {
        ChestIndex index = ChestIndexStore.current();
        if (index == null) error("Join a world first.");
        return index;
    }

    private static void highlight(List<ChestIndex.Entry> entries) {
        Modules.get().get(ChestIndexer.class).highlight(entries);
    }

    /**
     * "<before>[x, y, z] (block, dimension) [+waypoint]". Clicking the coordinates sends Baritone
     * next to the container if it is installed and the container is in this dimension; otherwise it
     * copies them. "[+waypoint]" adds a Meteor waypoint named after {@code label}.
     */
    private Component hitLine(String before, ChestIndex.Entry entry, String label, String server) {
        ChestIndex.Pos pos = entry.pos();
        String coords = pos.x() + " " + pos.y() + " " + pos.z();
        boolean here = entry.dimension().equals(ChestIndexer.currentDimension());
        boolean canWalk = here && BaritoneBridge.isModLoaded();

        ClickEvent click;
        Component hover;
        if (canWalk) {
            click = new RunnableClickEvent(() -> ChestIndexActions.walkTo(entry, server));
            boolean opens = Modules.get().get(ChestIndexer.class).opensAfterWalk();
            hover = Component.literal("Click: Baritone walks next to this container (#goto " + coords + ")"
                + (opens ? " and opens it" : ""));
        } else {
            click = new ClickEvent.CopyToClipboard(coords);
            hover = Component.literal(here ? "Click: copy the coordinates (Baritone isn't installed)"
                : "In " + entry.dimension() + " - click: copy the coordinates");
        }
        MutableComponent line = Component.literal(before)
            .append(link("[" + pos.x() + ", " + pos.y() + ", " + pos.z() + "]", canWalk ? ChatFormatting.GREEN : ChatFormatting.AQUA, click, hover))
            .append(Component.literal(" (" + entry.block() + ", " + entry.dimension() + ")"));

        Dimension dimension = DimensionIds.toMeteor(entry.dimension()); // Meteor waypoints know only the vanilla dimensions
        if (dimension != null) {
            String name = label + ChestIndexActions.WAYPOINT_SUFFIX;
            line.append(Component.literal(" "))
                .append(link("[+waypoint]", ChatFormatting.GOLD,
                    new RunnableClickEvent(() -> ChestIndexActions.addWaypoint(entry, label, server)),
                    Component.literal("Click: add the Meteor waypoint \"" + name + "\"")));
        }
        return line;
    }

    private static MutableComponent link(String text, ChatFormatting color, ClickEvent click, Component hover) {
        return Component.literal(text).withStyle(style -> style.applyFormat(color)
            .withUnderlined(true)
            .withClickEvent(click)
            .withHoverEvent(new HoverEvent.ShowText(hover)));
    }
}
