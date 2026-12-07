/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.List;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;

/** Presentation metadata only. Geyser still parses the complete original actions and opens one form. */
final class NormalDialog {
    static NbtMap decorate(NbtMap dialog) {
        return decorate(dialog, 0, new int[]{256});
    }

    private static NbtMap decorate(NbtMap dialog, int depth, int[] remaining) {
        if (depth > 8 || remaining[0]-- <= 0) return dialog;
        if (!plainBody(dialog.get("body"))) return dialog;
        int columns = switch (dialog.getString("type")) {
            case "notice", "minecraft:notice" -> 1;
            case "confirmation", "minecraft:confirmation" -> 2;
            case "multi_action", "minecraft:multi_action", "dialog_list", "minecraft:dialog_list",
                    "server_links", "minecraft:server_links" -> dialog.getInt("columns", 2);
            default -> 0;
        };
        if (columns < 1 || columns > DialogLayout.MAX_COLUMNS || !ordinaryText(dialog)) return dialog;
        Object title = dialog.get("title");
        boolean inputForm = !dialog.getList("inputs", NbtType.COMPOUND).isEmpty();
        String type = dialog.getString("type");
        boolean footerActions = type.equals("notice") || type.equals("minecraft:notice")
                || type.equals("confirmation") || type.equals("minecraft:confirmation");
        var copy = dialog.toBuilder();
        String hint = inputForm ? DialogLayout.inputMarker() : DialogLayout.marker(columns);
        if (!inputForm && footerActions) {
            hint = DialogLayout.footerMarker(columns);
        } else if (!inputForm && dialog.get("exit_action") instanceof NbtMap exit) {
            Object label = prefix(exit.get("label"), DialogLayout.EXIT);
            if (label != null) {
                var markedExit = exit.toBuilder();
                markedExit.put("label", label);
                copy.putCompound("exit_action", markedExit.build());
                hint = DialogLayout.exitMarker(columns);
            }
        }
        if (!dialog.getBoolean("can_close_with_escape", true)) hint = DialogLayout.locked(hint);
        Object marked = prefix(title, hint);
        if (marked == null) return dialog;
        copy.put("title", marked);
        // Dialog lists use the external title when present, otherwise the original title.
        if (!dialog.containsKey("external_title")) copy.put("external_title", title);
        // Inline show_dialog children do not pass through a new Java packet:
        // mark those definitions too, leaving the native action and all payloads intact.
        NbtMap decorated = copy.build();
        var children = decorated.toBuilder();
        boolean changed = false;
        for (String field : List.of("action", "yes", "no", "exit_action")) {
            if (decorated.get(field) instanceof NbtMap button) {
                NbtMap nested = decorateButton(button, depth, remaining);
                if (nested != button) { children.putCompound(field, nested); changed = true; }
            }
        }
        var actions = decorated.getList("actions", NbtType.COMPOUND);
        java.util.ArrayList<NbtMap> updated = null;
        for (int i = 0; i < actions.size() && remaining[0] > 0; i++) {
            NbtMap original = actions.get(i);
            NbtMap nested = decorateButton(original, depth, remaining);
            if (nested != original) {
                if (updated == null) updated = new java.util.ArrayList<>(actions);
                updated.set(i, nested);
            }
        }
        if (updated != null) { children.putList("actions", NbtType.COMPOUND, updated); changed = true; }
        return changed ? children.build() : decorated;
    }

    private static NbtMap decorateButton(NbtMap button, int depth, int[] remaining) {
        if (!(button.get("action") instanceof NbtMap action)) return button;
        String kind = action.getString("type");
        if (!(kind.equals("show_dialog") || kind.equals("minecraft:show_dialog"))
                || !(action.get("dialog") instanceof NbtMap child)) return button;
        NbtMap marked = decorate(child, depth + 1, remaining);
        if (marked == child) return button;
        return button.toBuilder().putCompound("action",
                action.toBuilder().putCompound("dialog", marked).build()).build();
    }

    private static Object prefix(Object value, String hint) {
        if (value instanceof String text) return hint + text;
        NbtMap child;
        if (value instanceof NbtMap component) {
            child = component;
        } else if (value instanceof NbtList<?> list && !list.isEmpty()) {
            // Preserve the array as one component, including inherited styling from its first element.
            var wrapper = NbtMap.builder();
            wrapper.put("", list);
            child = wrapper.build();
        } else {
            return null;
        }
        return NbtMap.builder().putString("text", hint).putList("extra", NbtType.COMPOUND, List.of(child)).build();
    }

    private static boolean plainBody(Object body) {
        if (body == null) return true;
        if (body instanceof List<?> parts) return parts.stream().allMatch(NormalDialog::plainBody);
        return body instanceof NbtMap part && switch (part.getString("type")) {
            case "plain_message", "minecraft:plain_message" -> true;
            default -> false;
        };
    }

    private static boolean ordinaryText(Object value) {
        if (value instanceof NbtMap map) {
            String font = map.getString("font", "minecraft:default");
            if ((!font.equals("minecraft:default") && !font.equals("default"))
                    || map.containsKey("atlas") || map.containsKey("sprite") || map.containsKey("player")
                    || map.containsKey("click_event") || map.containsKey("hover_event")) return false;
            for (var field : map.entrySet()) {
                // Action payloads can contain arbitrary server data or another dialog.
                if (!field.getKey().equals("action") && !ordinaryText(field.getValue())) return false;
            }
            // A notice's action also contains the visible button label.
            if (map.get("action") instanceof NbtMap button && button.containsKey("label"))
                return ordinaryText(button.get("label"));
        } else if (value instanceof List<?> list) {
            return list.stream().allMatch(NormalDialog::ordinaryText);
        }
        return true;
    }

    private NormalDialog() {}
}
