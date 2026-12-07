/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.List;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;

/** Presentation metadata only. Geyser still parses the complete original actions and opens one form. */
final class NormalDialog {
    static NbtMap decorate(NbtMap dialog) {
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
        Object marked = prefix(title, hint);
        if (marked == null) return dialog;
        copy.put("title", marked);
        // Dialog lists use the external title when present, otherwise the original title.
        if (!dialog.containsKey("external_title")) copy.put("external_title", title);
        return copy.build();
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
