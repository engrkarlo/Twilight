/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtType;

/** Copy presentation only; Geyser owns actions, input validation, form IDs and callbacks. */
final class DialogPresentation {
    private static final Set<String> TYPES = Set.of("notice", "confirmation", "multi_action", "dialog_list", "server_links");

    static NbtMap decorate(NbtMap dialog) {
        return decorate(dialog, 0, new int[]{256});
    }

    private static NbtMap decorate(NbtMap dialog, int depth, int[] budget) {
        if (depth > 8 || budget[0]-- <= 0) return dialog;
        String type = dialog.getString("type");
        if (type.startsWith("minecraft:")) type = type.substring(10);
        if (!TYPES.contains(type)) return dialog;
        // An input form must keep its native controls until typed submission is proven.
        var copy = dialog.toBuilder();
        Object title = dialog.get("title");
        if (dialog.getList("inputs", NbtType.COMPOUND).isEmpty()) {
            String marker = dialog.getBoolean("can_close_with_escape", true) ? DialogRoute.MARKER : DialogRoute.LOCKED;
            Object marked = prefix(title, marker);
            if (marked != null) {
                copy.put("title", marked);
                if (!dialog.containsKey("external_title")) copy.put("external_title", title);
            }
        }
        // A show_dialog action can be opened locally by Geyser without another Java packet.
        for (String field : List.of("action", "yes", "no", "exit_action")) {
            if (dialog.get(field) instanceof NbtMap button) {
                var next = child(button, depth, budget);
                if (next != button) copy.putCompound(field, next);
            }
        }
        var actions = dialog.getList("actions", NbtType.COMPOUND);
        ArrayList<NbtMap> updated = null;
        for (int i = 0; i < actions.size() && budget[0] > 0; i++) {
            var original = actions.get(i);
            var next = child(original, depth, budget);
            if (next != original) {
                if (updated == null) updated = new ArrayList<>(actions);
                updated.set(i, next);
            }
        }
        if (updated != null) copy.putList("actions", NbtType.COMPOUND, updated);
        // A dialog-list holder set may contain inline definitions as well as registry references.
        if (type.equals("dialog_list")) {
            Object members = dialog.get("dialogs");
            Object marked = decorateMembers(members, depth, budget);
            if (marked != members) copy.put("dialogs", marked);
        }
        var result = copy.build();
        return result.equals(dialog) ? dialog : result;
    }

    private static Object decorateMembers(Object members, int depth, int[] budget) {
        if (members instanceof NbtMap entry) {
            // Heterogeneous NBT lists wrap reference strings in a compound with an empty key.
            return entry.containsKey("type") ? decorate(entry, depth + 1, budget) : entry;
        }
        if (!(members instanceof NbtList<?> list) || list.getType() != NbtType.COMPOUND) return members;
        var entries = new ArrayList<NbtMap>();
        boolean changed = false;
        for (Object value : list) {
            if (!(value instanceof NbtMap entry)) return members;
            var marked = budget[0] > 0 && entry.containsKey("type") ? decorate(entry, depth + 1, budget) : entry;
            entries.add(marked);
            changed |= marked != entry;
        }
        return changed ? new NbtList<>(NbtType.COMPOUND, entries) : members;
    }

    private static NbtMap child(NbtMap button, int depth, int[] budget) {
        if (!(button.get("action") instanceof NbtMap action)) return button;
        String type = action.getString("type");
        if (!(type.equals("show_dialog") || type.equals("minecraft:show_dialog"))
                || !(action.get("dialog") instanceof NbtMap definition)) return button;
        var marked = decorate(definition, depth + 1, budget);
        return marked == definition ? button : button.toBuilder().putCompound("action",
                action.toBuilder().putCompound("dialog", marked).build()).build();
    }

    private static Object prefix(Object title, String marker) {
        if (title instanceof String text) {
            if (text.startsWith(DialogRoute.MARKER) || text.startsWith(DialogRoute.LOCKED)) return null;
            return marker + text;
        }
        NbtMap component;
        if (title instanceof NbtMap map) {
            String literal = map.getString("text");
            if (literal.startsWith(DialogRoute.MARKER) || literal.startsWith(DialogRoute.LOCKED)) return null;
            component = map;
        } else if (title instanceof NbtList<?> list && !list.isEmpty()) {
            var wrapper = NbtMap.builder();
            wrapper.put("", list);
            component = wrapper.build();
        } else return null;
        return NbtMap.builder().putString("text", marker)
                .putList("extra", NbtType.COMPOUND, List.of(component)).build();
    }

    private DialogPresentation() {}
}
