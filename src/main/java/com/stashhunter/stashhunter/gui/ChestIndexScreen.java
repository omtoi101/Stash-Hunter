package com.stashhunter.stashhunter.gui;

import com.stashhunter.stashhunter.modules.ChestIndexer;
import com.stashhunter.stashhunter.utils.ChestIndex;
import com.stashhunter.stashhunter.utils.ChestIndexActions;
import com.stashhunter.stashhunter.utils.ChestIndexQuery;
import com.stashhunter.stashhunter.utils.ChestIndexStore;
import com.stashhunter.stashhunter.utils.ServerKey;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.WindowScreen;
import meteordevelopment.meteorclient.gui.widgets.containers.WContainer;
import meteordevelopment.meteorclient.gui.widgets.containers.WHorizontalList;
import meteordevelopment.meteorclient.gui.widgets.containers.WTable;
import meteordevelopment.meteorclient.gui.widgets.input.WDropdown;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.gui.widgets.pressable.WButton;
import meteordevelopment.meteorclient.gui.widgets.pressable.WCheckbox;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Locale;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Browses the chest index of the current server: one row per container and item (shulker contents
 * included), filtered by a search text, sorted, with buttons to walk there, add a waypoint or drop
 * the container from the index. The list is rebuilt on every input.
 */
public class ChestIndexScreen extends WindowScreen {
    private static final int LIMIT = 500;
    private static final String NAMESPACE = "minecraft:";

    // Kept here so the window can be rebuilt (theme change, resize) without losing the input.
    private String query = "";
    private boolean shulkersOnly;
    private boolean thisDimensionOnly;
    private ChestIndexQuery.Sort sort = ChestIndexQuery.Sort.COUNT;

    private WContainer list;

    public ChestIndexScreen(GuiTheme theme) {
        super(theme, "Chest Index");
    }

    @Override
    public void initWidgets() {
        WHorizontalList controls = add(theme.horizontalList()).expandX().widget();

        WTextBox search = controls.add(theme.textBox(query, "Item or shulker name")).minWidth(220).expandX().widget();
        search.action = () -> {
            query = search.get();
            refresh();
        };
        search.setFocused(true);

        WCheckbox shulkers = checkbox(controls, "Shulkers only", shulkersOnly, value -> shulkersOnly = value);
        shulkers.tooltip = "Only items inside shulker boxes.";
        checkbox(controls, "This dimension only", thisDimensionOnly, value -> thisDimensionOnly = value);

        controls.add(theme.label("Sort by"));
        WDropdown<ChestIndexQuery.Sort> sortBy = controls.add(theme.dropdown(sort)).widget();
        sortBy.action = () -> {
            sort = sortBy.get();
            refresh();
        };

        list = add(theme.verticalList()).expandX().widget();
        refresh();
    }

    private WCheckbox checkbox(WHorizontalList parent, String label, boolean value, java.util.function.Consumer<Boolean> setter) {
        parent.add(theme.label(label));
        WCheckbox box = parent.add(theme.checkbox(value)).widget();
        box.action = () -> {
            setter.accept(box.checked);
            refresh();
        };
        return box;
    }

    private void refresh() {
        list.clear();
        ChestIndex index = ChestIndexStore.current();
        if (index == null || mc.player == null) {
            list.add(theme.label("Join a world first."));
            return;
        }
        String dimension = ChestIndexer.currentDimension();
        List<ChestIndex.Entry> entries = index.entries().stream()
            .filter(entry -> !thisDimensionOnly || entry.dimension().equals(dimension))
            .toList();
        BlockPos at = mc.player.blockPosition();
        List<ChestIndexQuery.Row> rows = ChestIndexQuery.rows(entries, query, shulkersOnly, dimension,
            new ChestIndex.Pos(at.getX(), at.getY(), at.getZ()), sort, LIMIT);

        list.add(theme.label(rows.size() >= LIMIT ? "First " + LIMIT + " rows - narrow the search."
            : rows.size() + (rows.size() == 1 ? " row" : " rows") + " in " + entries.size() + " containers."));
        if (rows.isEmpty()) return;

        String server = ServerKey.current();
        WTable table = list.add(theme.table()).expandX().widget();
        for (String header : List.of("Item", "Count", "Container", "Coordinates", "Distance")) table.add(theme.label(header));
        table.row();
        table.add(theme.horizontalSeparator()).expandX();
        table.row();

        for (ChestIndexQuery.Row row : rows) {
            ChestIndex.Entry entry = row.entry();
            ChestIndex.Pos pos = entry.pos();
            table.add(theme.label(itemName(row.item())));
            table.add(theme.label(Integer.toString(row.count())));
            table.add(theme.label(row.inShulker() ? shulkerLabel(row.shulkerName()) : blockName(entry.block())));
            table.add(theme.label(pos.x() + ", " + pos.y() + ", " + pos.z()));
            table.add(theme.label(Double.isNaN(row.distance()) ? "-" : String.format(Locale.ROOT, "%.0f m", row.distance())));

            WButton go = table.add(theme.button("Go")).widget();
            go.tooltip = "Walk next to this container with Baritone, or copy the coordinates.";
            go.action = () -> {
                ChestIndexActions.walkTo(entry, server);
                // The window blocks the movement keys and hides the world.
                onClose();
            };
            WButton waypoint = table.add(theme.button("Waypoint")).widget();
            waypoint.action = () -> ChestIndexActions.addWaypoint(entry, row.inShulker() && row.shulkerName() != null ? row.shulkerName() : itemName(row.item()), server);
            WButton delete = table.add(theme.button("Delete")).widget();
            delete.tooltip = "Remove this container from the index (it comes back when it is opened again).";
            delete.action = () -> {
                ChestIndex current = ChestIndexStore.current();
                if (current != null) current.delete(entry.dimension(), entry.pos());
                refresh();
            };
            table.row();
        }
    }

    static String itemName(String id) {
        return id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
    }

    private static String blockName(String block) {
        return block == null ? "container" : itemName(block);
    }

    private static String shulkerLabel(String name) {
        return name == null || name.isBlank() ? "shulker box" : "shulker box \"" + name + "\"";
    }
}
