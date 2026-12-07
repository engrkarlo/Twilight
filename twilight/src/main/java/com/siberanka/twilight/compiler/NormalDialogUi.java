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
import java.util.List;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import com.siberanka.twilight.source.ResourceIndex;

final class NormalDialogUi {
    static final String PATH = "ui/server_form.json";

    static void install(Map<String, byte[]> files) throws IOException {
        install(files, null, null, new java.util.ArrayList<>());
    }

    static String install(Map<String, byte[]> files, ResourceIndex resources,
                          VanillaAssetCache vanilla, List<String> notices) throws IOException {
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
        // Import the version-matched Java sprites at conversion time, not from a
        // bundled third-party mirror. Resource-pack overrides take precedence.
        boolean idle = javaSprite(files, resources, vanilla, "button", "button", notices);
        boolean focus = javaSprite(files, resources, vanilla, "button_highlighted", "button_focus", notices);
        if (!idle) button(files, "button", 0x161616, 0x898989, 0x555555);
        if (!focus) button(files, "button_focus", 0xffffff, 0x999999, 0x666666);
        if (focus) {
            for (String ext : List.of(".png", ".json")) files.put("textures/twilight/dialog_ui/button_pressed" + ext,
                    files.get("textures/twilight/dialog_ui/button_focus" + ext));
        } else button(files, "button_pressed", 0xdddddd, 0x414141, 0x4d4d4d);
        if (!javaSprite(files, resources, vanilla, "button_disabled", "button_disabled", notices))
            button(files, "button_disabled", 0x242424, 0x777777, 0x444444);
        boolean close = javaSprite(files, resources, vanilla, "cross_button", "close", notices);
        boolean closeFocus = javaSprite(files, resources, vanilla, "cross_button_highlighted", "close_focus", notices);
        if (close && closeFocus) {
            JsonObject customClose = object("""
                {"size":[14,14],"$close_button_panel_size":[14,14],"controls":[
                 {"default@common.close_button_panel":{"$close_button_texture":"textures/twilight/dialog_ui/close","$button_alpha":1}},
                 {"hover@common.close_button_panel":{"$close_button_texture":"textures/twilight/dialog_ui/close_focus"}},
                 {"pressed@common.close_button_panel":{"$close_button_texture":"textures/twilight/dialog_ui/close_focus"}}]}
                """);
            ui.add("tw_close@common.close_button", customClose);
            for (var entry : ui.entrySet()) {
                if (!entry.getKey().matches("tw_(grid|exit|footer|input)_[1-4]")) continue;
                for (var child : entry.getValue().getAsJsonObject().getAsJsonArray("controls")) {
                    var wrapper = child.getAsJsonObject();
                    if (wrapper.has("close@common.close_button")) {
                        var closeProperties = wrapper.remove("close@common.close_button");
                        wrapper.add("close@server_form.tw_close", closeProperties);
                    }
                }
            }
        }
        var shade = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        shade.setRGB(0, 0, 0x50000000);
        files.put("textures/twilight/dialog_ui/shade.png", TextureSet.png(shade));
        files.put(PATH, BedrockPackCompiler.jsonBytes(ui));
        return idle && focus ? "java_sprites" : idle || focus ? "mixed_fallback" : "generated_fallback";
    }

    private static JsonObject object(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private static void addRoute(JsonObject ui, String marker, String mode, int columns) {
        addRoute(ui, marker, mode, columns, false);
        addRoute(ui, DialogLayout.locked(marker), mode, columns, true);
    }

    private static void addRoute(JsonObject ui, String marker, String mode, int columns, boolean locked) {
        boolean input = mode.equals("input");
        boolean footer = mode.equals("footer");
        boolean exit = mode.equals("exit");
        int cellWidth = columns == 4 ? 100 : 126;
        int gridWidth = columns * cellWidth;
        int contentWidth = Math.max(280, gridWidth + 8);
        String name = "tw_" + mode + "_" + columns + (locked ? "_locked" : "");
        // Each route has one exact marker. No boolean arithmetic for layout or collection size.
        JsonObject route = object("""
                {"type":"panel","size":["100%","100%"],
                 "bindings":[{"binding_name":"#title_text"},{"binding_type":"view",
                   "source_property_name":"(not ((#title_text - '@MARKER@') = #title_text))",
                   "target_property_name":"#visible"}],
                 "controls":[
                   {"title":{"type":"label","anchor_from":"top_middle","anchor_to":"top_middle",
                     "offset":[0,10],"size":["100% - 60px",16],"font_scale_factor":0.9,"text":"#text",
                     "text_alignment":"center","shadow":true,"color":[1,1,1],"layer":3,
                     "bindings":[{"binding_name":"#title_text","binding_name_override":"#tw_raw_title"},
                       {"binding_type":"view","source_property_name":"(#tw_raw_title - '@MARKER@')","target_property_name":"#text"}]}},
                   {"close@common.close_button":{"anchor_from":"top_right","anchor_to":"top_right","offset":[-4,4]}},
                   {"scroll@common.scrolling_panel":{"anchor_from":"top_middle","anchor_to":"top_middle",
                     "offset":[0,38],"size":[@WIDTH@,"100% - 70px"],"layer":2,
                     "max_size":["100% - 12px","100% - 70px"],"$show_background":false,
                     "$scrolling_content":"server_form.@PAGE@","$scroll_size":[5,"100% - 4px"],
                     "$scrolling_pane_size":["100% - 4px","100% - 2px"],"$scrolling_pane_offset":[2,0]}}
                 ]}
                """.replace("@MARKER@", marker).replace("@WIDTH@", Integer.toString(contentWidth))
                .replace("@PAGE@", input ? "tw_input_page" : name + "_page"));
        JsonArray controls = route.getAsJsonArray("controls");
        if (locked) controls.remove(1); // Geyser still enforces Escape and restores the form.
        // Bedrock preserves image aspect ratio by default. A 1x1 image would
        // otherwise produce a square on landscape displays instead of covering them.
        controls.add(object("""
                {"shade":{"type":"image","size":["100%","100%"],"layer":0,
                 "anchor_from":"center","anchor_to":"center","keep_ratio":false,"fill":true,
                 "texture":"textures/twilight/dialog_ui/shade"}}
                """));
        if (!input) {
            JsonObject page = object("""
                    {"type":"stack_panel","orientation":"vertical","size":["100% - 4px","100%c"],
                     "anchor_from":"top_left","anchor_to":"top_left","controls":[
                      {"body_wrap":{"type":"panel","size":["100%","100%c"],"controls":[
                        {"body":{"type":"label","anchor_from":"top_middle","anchor_to":"top_middle",
                          "size":["100%","default"],"max_size":[280,"default"],"font_scale_factor":0.85,"text":"#form_text",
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
                        {"type":"@TYPE@","size":[@WIDTH@,20],"max_size":["100% - 12px",20],
                         "anchor_from":"bottom_middle","anchor_to":"bottom_middle","offset":[0,-6],"layer":3,
                         "collection_name":"form_buttons","factory":{"name":"buttons","control_name":"server_form.@CELL@"},
                         "bindings":[{"binding_name":"#form_button_length","binding_name_override":"#collection_length"}]}
                        """.replace("@TYPE@", exit ? "collection_panel" : "stack_panel")
                        .replace("@WIDTH@", Integer.toString(exit ? 126 : gridWidth))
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

    private static final String JAVA_WIDGET = "assets/minecraft/textures/gui/sprites/widget/";

    private static boolean javaSprite(Map<String, byte[]> files, ResourceIndex resources,
                                      VanillaAssetCache vanilla, String source, String target,
                                      List<String> notices) {
        String path = JAVA_WIDGET + source + ".png";
        try {
            var asset = resources == null ? null : resources.find(path).orElse(null);
            byte[] png = asset == null ? (vanilla == null ? null : vanilla.readTexture(path).orElse(null))
                    : asset.size() <= 1_000_000 ? asset.readBytes() : null;
            if (png == null) return false;
            String metaPath = path + ".mcmeta";
            var metaAsset = resources == null ? null : resources.find(metaPath).orElse(null);
            byte[] metadata = metaAsset == null
                    ? (asset == null && vanilla != null ? vanilla.readTexture(metaPath).orElse(null) : null)
                    : metaAsset.size() <= 32_768 ? metaAsset.readBytes() : null;
            writeSprite(files, target, png, metadata, source.startsWith("button"));
            notices.add("dialog UI sprite " + target + ": " + (asset == null ? "vanilla " : "resource pack ") + path);
            return true;
        } catch (IOException | RuntimeException failure) {
            notices.add("dialog UI sprite fallback " + source + ": " + failure.getMessage());
            return false;
        }
    }

    /** Normalize PNG channel formats for Bedrock. Java widget sprites can use
     * one-channel grayscale, which is not a safe UI texture encoding on Bedrock.
     * Preserve source sample values (rather than applying Java's gray ICC transfer
     * curve), and use explicit opaque alpha for opaque source pixels.
     * Convert symmetric Java nine-slice metadata to Bedrock's equivalent edge size. */
    static void writeSprite(Map<String, byte[]> files, String target, byte[] png, byte[] metadata,
                            boolean button) throws IOException {
        if (png.length < 24 || png.length > 1_000_000 || png[0] != (byte)137 ||
                png[1] != 80 || png[2] != 78 || png[3] != 71) throw new IOException("invalid sprite PNG");
        var header = java.nio.ByteBuffer.wrap(png);
        int width = header.getInt(16), height = header.getInt(20);
        if (width < 1 || height < 1 || width > 1024 || height > 1024) throw new IOException("sprite dimensions");
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        if (image == null || image.getWidth() != width || image.getHeight() != height) throw new IOException("unreadable sprite");
        int border = button ? 3 : 0;
        int logicalWidth = width, logicalHeight = height;
        if (metadata != null) {
            var meta = object(new String(metadata, StandardCharsets.UTF_8));
            if (meta.has("animation")) throw new IOException("animated widget sprite");
            if (meta.has("gui") && meta.getAsJsonObject("gui").has("scaling")) {
                var scaling = meta.getAsJsonObject("gui").getAsJsonObject("scaling");
                String type = scaling.get("type").getAsString();
                if (type.equals("nine_slice")) {
                    logicalWidth = scaling.get("width").getAsInt();
                    logicalHeight = scaling.get("height").getAsInt();
                    var b = scaling.get("border");
                    if (b.isJsonPrimitive()) border = b.getAsInt();
                    else {
                        var sides = b.getAsJsonObject();
                        border = sides.get("left").getAsInt();
                        for (String side : List.of("right", "top", "bottom"))
                            if (sides.get(side).getAsInt() != border) throw new IOException("asymmetric widget border");
                    }
                } else if (type.equals("stretch")) border = 0;
                else throw new IOException("unsupported widget scaling " + type);
            }
        }
        if (logicalWidth < 1 || logicalHeight < 1 || logicalWidth > 1024 || logicalHeight > 1024
                || border < 0 || border * 2 >= Math.min(logicalWidth, logicalHeight))
            throw new IOException("invalid widget border");
        String path = "textures/twilight/dialog_ui/" + target;
        files.put(path + ".png", TextureSet.png(rgbaSprite(image)));
        files.put(path + ".json", ("{\"nineslice_size\":" + border + ",\"base_size\":[" +
                logicalWidth + "," + logicalHeight + "]}").getBytes(StandardCharsets.UTF_8));
    }

    static BufferedImage rgbaSprite(BufferedImage source) {
        int width = source.getWidth(), height = source.getHeight();
        var result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var raster = source.getRaster();
        boolean gray = source.getColorModel().getColorSpace().getType() == java.awt.color.ColorSpace.TYPE_GRAY
                && source.getColorModel().getNumColorComponents() == 1
                && raster.getSampleModel().getSampleSize(0) == 8;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = source.getRGB(x, y);
                if (gray) {
                    int sample = raster.getSample(x, y, 0);
                    argb = (argb & 0xff000000) | sample * 0x010101;
                }
                result.setRGB(x, y, argb);
            }
        }
        return result;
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
