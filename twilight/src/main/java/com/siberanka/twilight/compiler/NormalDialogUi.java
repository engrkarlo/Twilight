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
            ui = object(template.replace("@PREFIX@", DialogLayout.PREFIX).replace("@EXIT@", DialogLayout.EXIT));
        }
        for (int columns = 1; columns <= DialogLayout.MAX_COLUMNS; columns++) {
            addRoute(ui, DialogLayout.marker(columns), "grid", columns);
            addRoute(ui, DialogLayout.exitMarker(columns), "exit", columns);
            if (columns <= 2) addRoute(ui, DialogLayout.footerMarker(columns), "footer", columns);
        }
        addRoute(ui, DialogLayout.inputMarker(), "input", 1);
        files.put(PATH, BedrockPackCompiler.jsonBytes(ui));
        button(files, "button", 0x161616, 0x898989, 0x555555);
        button(files, "button_focus", 0xffffff, 0x999999, 0x666666);
        button(files, "button_pressed", 0xdddddd, 0x414141, 0x4d4d4d);
    }

    private static JsonObject object(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static void addRoute(JsonObject ui, String marker, String mode, int columns) {
        boolean input = mode.equals("input");
        boolean footer = mode.equals("footer");
        boolean exit = mode.equals("exit");
        int cellWidth = columns == 4 ? 120 : 154;
        int gridWidth = columns * cellWidth;
        int contentWidth = Math.max(328, gridWidth + 8);
        String name = "tw_" + mode + "_" + columns;
        // Each route has one exact marker. No boolean arithmetic for layout or collection size.
        JsonObject route = object("""
                {"type":"panel","size":["100%","100%"],
                 "bindings":[{"binding_name":"#title_text"},{"binding_type":"view",
                   "source_property_name":"(not ((#title_text - '@MARKER@') = #title_text))",
                   "target_property_name":"#visible"}],
                 "controls":[
                   {"title":{"type":"label","anchor_from":"top_middle","anchor_to":"top_middle",
                     "offset":[0,8],"size":["100% - 60px",16],"text":"#text",
                     "text_alignment":"center","shadow":true,"color":[1,1,1],"layer":3,
                     "bindings":[{"binding_name":"#title_text","binding_name_override":"#tw_raw_title"},
                       {"binding_type":"view","source_property_name":"(#tw_raw_title - '@MARKER@')","target_property_name":"#text"}]}},
                   {"close@common.close_button":{"anchor_from":"top_right","anchor_to":"top_right","offset":[-4,4]}},
                   {"scroll@common.scrolling_panel":{"anchor_from":"top_middle","anchor_to":"top_middle",
                     "offset":[0,32],"size":[@WIDTH@,"100% - 64px"],
                     "max_size":["100% - 12px","100% - 64px"],"$show_background":false,
                     "$scrolling_content":"server_form.@PAGE@","$scroll_size":[5,"100% - 4px"],
                     "$scrolling_pane_size":["100% - 4px","100% - 2px"],"$scrolling_pane_offset":[2,0]}}
                 ]}
                """.replace("@MARKER@", marker).replace("@WIDTH@", Integer.toString(contentWidth))
                .replace("@PAGE@", input ? "custom_form_scrolling_content" : name + "_page"));
        JsonArray controls = route.getAsJsonArray("controls");
        if (!input) {
            JsonObject page = object("""
                    {"type":"stack_panel","orientation":"vertical","size":["100% - 4px","100%c"],
                     "anchor_from":"top_left","anchor_to":"top_left","controls":[
                      {"body_wrap":{"type":"panel","size":["100%","100%c"],"controls":[
                        {"body":{"type":"label","anchor_from":"top_middle","anchor_to":"top_middle",
                          "size":["100%","default"],"max_size":[320,"default"],"text":"#form_text",
                          "text_alignment":"center","shadow":true,"color":[1,1,1],
                          "bindings":[{"binding_name":"#form_text"}]}}]}},
                      {"gap":{"type":"panel","size":["100%",6]}}]}
                    """);
            if (!footer) {
                JsonObject grid = object("""
                        {"type":"grid","size":[@WIDTH@,"100%c"],"max_size":["100%","100%c"],
                         "anchor_from":"top_middle","anchor_to":"top_middle",
                         "grid_rescaling_type":"horizontal","grid_item_template":"server_form.@CELL@",
                         "collection_name":"form_buttons","bindings":@BINDINGS@}
                        """.replace("@WIDTH@", Integer.toString(gridWidth))
                        .replace("@CELL@", columns == 4 ? "tw_cell_narrow" : "tw_cell")
                        .replace("@BINDINGS@", exit
                                ? "[{\"binding_name\":\"#form_button_length\"},{\"binding_type\":\"view\",\"source_property_name\":\"(#form_button_length - 1)\",\"target_property_name\":\"#maximum_grid_items\"}]"
                                : "[{\"binding_name\":\"#form_button_length\",\"binding_name_override\":\"#maximum_grid_items\"}]"));
                JsonObject child = new JsonObject();
                child.add("actions", grid);
                page.getAsJsonArray("controls").add(child);
            }
            ui.add(name + "_page", page);
            if (footer || exit) {
                // Use the native collection factory for the footer. The exit is the original
                // final button, not a new button index. Non-exit cells in the overlapping
                // collection panel are invisible and do not participate in input.
                JsonObject bottom = object("""
                        {"type":"@TYPE@","size":[@WIDTH@,24],"max_size":["100% - 12px",24],
                         "anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[0,-6],
                         "collection_name":"form_buttons","factory":{"name":"buttons","control_name":"server_form.@CELL@"},
                         "bindings":[{"binding_name":"#form_button_length","binding_name_override":"#collection_length"}]}
                        """.replace("@TYPE@", exit ? "collection_panel" : "stack_panel")
                        .replace("@WIDTH@", Integer.toString(exit ? 154 : gridWidth))
                        .replace("@CELL@", exit ? "tw_exit_cell" : "tw_cell"));
                if (footer) bottom.addProperty("orientation", "horizontal");
                JsonObject child = new JsonObject();
                child.add("bottom", bottom);
                controls.add(child);
            }
        }
        ui.add(name, route);
        JsonObject child = new JsonObject();
        child.add("route_" + name + "@server_form." + name, new JsonObject());
        ui.getAsJsonObject(input ? "tw_inputs" : "tw_simple").getAsJsonArray("controls").add(child);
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
