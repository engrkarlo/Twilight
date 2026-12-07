/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.DialogLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

final class NormalDialogUi {
    static final String PATH = "ui/server_form.json";

    static void install(Map<String, byte[]> files) throws IOException {
        JsonObject ui;
        try (var in = NormalDialogUi.class.getResourceAsStream("/dialog/server_form.json")) {
            if (in == null) throw new IOException("Missing normal dialog UI template");
            String template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            ui = JsonParser.parseString(template.replace("@PREFIX@", DialogLayout.PREFIX)
                    .replace("@EXIT@", DialogLayout.EXIT).replace("@FOOTER@", DialogLayout.FOOTER)).getAsJsonObject();
        }
        var controls = ui.getAsJsonObject("tw_page").getAsJsonArray("controls");
        var footer = ui.getAsJsonObject("tw_footer_actions").getAsJsonArray("controls");
        for (int columns = 1; columns <= DialogLayout.MAX_COLUMNS; columns++) {
            var grid = new JsonObject();
            String selected = contains(DialogLayout.marker(columns));
            String pinned = contains(DialogLayout.FOOTER);
            String scrolling = "(" + selected + " and (not " + pinned + "))";
            grid.addProperty("$tw_show_grid", scrolling);
            grid.addProperty("$tw_grid_count", "((#form_button_contents - " + contains(DialogLayout.EXIT) + ") * " + scrolling + ")");
            String cellName = "tw_cell_" + columns;
            var cell = new JsonObject();
            cell.addProperty("$tw_cell_width", (Math.floor(10000.0 / columns) / 100.0) + "%");
            ui.add(cellName + "@server_form.tw_cell", cell);
            grid.addProperty("grid_item_template", "server_form." + cellName);
            // 150 Java GUI units for a standard button, plus the inter-button gap.
            var max = new JsonArray();
            max.add(154 * columns);
            max.add("default");
            grid.add("max_size", max);
            var named = new JsonObject();
            named.add("columns_" + columns + "@server_form.tw_grid", grid);
            controls.add(named);
            if (columns <= 2) {
                var fixed = grid.deepCopy();
                String visible = "(" + selected + " and " + pinned + ")";
                fixed.addProperty("$tw_show_grid", visible);
                fixed.addProperty("$tw_grid_count", "(#form_button_contents * " + visible + ")");
                var row = new JsonObject();
                row.add("columns_" + columns + "@server_form.tw_grid", fixed);
                footer.add(row);
            }
        }
        files.put(PATH, BedrockPackCompiler.jsonBytes(ui));
        button(files, "button", 0x161616, 0x898989, 0x555555);
        button(files, "button_focus", 0xffffff, 0x999999, 0x666666);
        button(files, "button_pressed", 0xdddddd, 0x414141, 0x4d4d4d);
    }

    private static String contains(String marker) {
        return "(not ((#title_text - '" + marker + "') = #title_text))";
    }

    private static void button(Map<String, byte[]> files, String name, int edge, int bevel, int fill) throws IOException {
        var image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                boolean border = x == 0 || y == 0 || x == 7 || y == 7;
                int color = border ? edge : (x == 1 || y == 1 ? bevel : fill);
                image.setRGB(x, y, 0xff000000 | color);
            }
        }
        String path = "textures/twilight/dialog_ui/" + name;
        files.put(path + ".png", TextureSet.png(image));
        files.put(path + ".json", "{\"nineslice_size\":2,\"base_size\":[8,8]}".getBytes(StandardCharsets.UTF_8));
    }

    private NormalDialogUi() {}
}
