/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.DialogLayout;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NormalDialogUiTest {
    @Test void importsExactJavaSpriteAndItsNineSlice() throws Exception {
        var files = new HashMap<String, byte[]>();
        var image = new java.awt.image.BufferedImage(200, 20, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        image.setRGB(4, 4, 0xffabcdef);
        var png = TextureSet.png(image);
        byte[] meta = """
            {"gui":{"scaling":{"type":"nine_slice","width":200,"height":20,"border":3}}}
            """.getBytes(StandardCharsets.UTF_8);
        NormalDialogUi.writeSprite(files, "button", png, meta, true);
        var converted = ImageIO.read(new ByteArrayInputStream(files.get("textures/twilight/dialog_ui/button.png")));
        assertEquals(0xffabcdef, converted.getRGB(4, 4));
        assertEquals(0, converted.getRGB(0, 0));
        assertEquals(6, files.get("textures/twilight/dialog_ui/button.png")[25] & 255); // RGBA PNG
        var sizing = JsonParser.parseString(new String(files.get("textures/twilight/dialog_ui/button.json"),
                StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(3, sizing.get("nineslice_size").getAsInt());
        assertEquals(200, sizing.getAsJsonArray("base_size").get(0).getAsInt());
        assertThrows(java.io.IOException.class, () -> NormalDialogUi.writeSprite(files, "bad", new byte[24], meta, true));
    }

    @Test void grayscaleJavaButtonBecomesOpaqueRgbaWithoutChangingSamples() throws Exception {
        var files = new HashMap<String, byte[]>();
        var gray = new java.awt.image.BufferedImage(200, 20, java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        gray.getRaster().setSample(10, 10, 0, 84);
        gray.getRaster().setSample(11, 10, 0, 0);
        var original = TextureSet.png(gray);
        NormalDialogUi.writeSprite(files, "button", original, null, true);
        byte[] png = files.get("textures/twilight/dialog_ui/button.png");
        assertEquals(6, png[25] & 255);
        var image = ImageIO.read(new ByteArrayInputStream(png));
        assertEquals(0xff545454, image.getRGB(10, 10));
        assertEquals(0xff000000, image.getRGB(11, 10));
    }

    @Test void routesAndCollectionsUseNativeBindingsAndCleanLabels() throws Exception {
        var files = new HashMap<String, byte[]>();
        NormalDialogUi.install(files);
        var text = new String(files.get(NormalDialogUi.PATH), StandardCharsets.UTF_8);
        var ui = JsonParser.parseString(text).getAsJsonObject();
        var factories = ui.getAsJsonObject("main_screen_content").getAsJsonArray("controls");
        assertEquals(1, factories.size());
        var routes = factories.get(0).getAsJsonObject().getAsJsonObject("server_form_factory").getAsJsonObject("control_ids");
        assertEquals("@server_form.tw_simple", routes.get("long_form").getAsString());
        assertEquals("@server_form.tw_inputs", routes.get("custom_form").getAsString());
        assertTrue(ui.getAsJsonObject("tw_simple").getAsJsonArray("controls").get(0).getAsJsonObject().has("stock@server_form.long_form"));
        assertTrue(ui.getAsJsonObject("tw_inputs").getAsJsonArray("controls").get(0).getAsJsonObject().has("stock@server_form.custom_form"));
        for (int n = 1; n <= DialogLayout.MAX_COLUMNS; n++) {
            for (String mode : java.util.List.of("grid", "exit")) {
                String name = "tw_" + mode + "_" + n;
                var route = ui.getAsJsonObject(name);
                var marker = mode.equals("grid") ? DialogLayout.marker(n) : DialogLayout.exitMarker(n);
                assertTrue(route.getAsJsonArray("bindings").toString().contains(marker));
                assertTrue(route.getAsJsonArray("controls").get(0).toString().contains("#tw_raw_title - '" + marker + "'"));
                var grid = ui.getAsJsonObject(name + "_page").getAsJsonArray("controls").get(2)
                        .getAsJsonObject().getAsJsonObject("actions");
                assertTrue(grid.getAsJsonArray("bindings").toString().contains("#form_button_length"));
                assertTrue(grid.getAsJsonArray("bindings").toString().contains("#maximum_grid_items"));
                assertEquals("100%c", grid.getAsJsonArray("size").get(1).getAsString());
                if (mode.equals("exit")) assertTrue(route.toString().contains("server_form.tw_exit_cell"));
            }
        }
        for (int n = 1; n <= 2; n++) {
            var footer = ui.getAsJsonObject("tw_footer_" + n);
            assertTrue(footer.toString().contains(DialogLayout.footerMarker(n)));
            assertTrue(footer.toString().contains("#collection_length"));
            assertTrue(footer.toString().contains("control_name"));
        }
        assertTrue(ui.getAsJsonObject("tw_input_1").toString().contains(DialogLayout.inputMarker()));
        assertTrue(ui.getAsJsonObject("tw_cell").toString().contains("button.form_button_click"));
        assertTrue(ui.getAsJsonObject("tw_cell").toString().contains("collection_details"));
        assertTrue(ui.getAsJsonObject("tw_button_label").toString().contains("#tw_raw_label - '" + DialogLayout.EXIT + "'"));
        assertFalse(text.contains("#form_button_contents"));
        assertEquals(126, ui.getAsJsonObject("tw_cell").getAsJsonArray("size").get(0).getAsInt());
        assertEquals("default", ui.getAsJsonObject("tw_button_label").getAsJsonArray("size").get(1).getAsString());
        var locked = ui.getAsJsonObject("tw_footer_1_locked");
        assertTrue(locked.toString().contains(DialogLayout.locked(DialogLayout.footerMarker(1))));
        assertFalse(locked.toString().contains("close@"));
        assertTrue(locked.toString().contains("dialog_ui/shade"));
        assertNotNull(files.get("textures/twilight/dialog_ui/shade.png"));
        for (var entry : ui.entrySet()) {
            if (!entry.getKey().matches("tw_(grid|exit|footer|input)_[1-4](_locked)?")) continue;
            var shade = java.util.stream.StreamSupport.stream(entry.getValue().getAsJsonObject()
                    .getAsJsonArray("controls").spliterator(), false)
                    .map(e -> e.getAsJsonObject()).filter(e -> e.has("shade")).findFirst().orElseThrow()
                    .getAsJsonObject("shade");
            assertFalse(shade.get("keep_ratio").getAsBoolean());
            assertTrue(shade.get("fill").getAsBoolean());
        }
        var input = ui.getAsJsonObject("tw_input_page").getAsJsonArray("controls");
        assertTrue(input.get(0).getAsJsonObject().has("generated_form@server_form.generated_contents"));
        var submit = input.get(2).getAsJsonObject().getAsJsonObject("submit_button@common_buttons.light_text_button");
        assertEquals("button.submit_custom_form", submit.get("$pressed_button_name").getAsString());
        assertEquals("textures/twilight/dialog_ui/button", submit.get("$default_button_texture").getAsString());
        assertTrue(submit.toString().contains("#submit_button_visible"));
        assertTrue(ui.getAsJsonObject("tw_input_1").toString().contains("server_form.tw_input_page"));
        assertTrue(ui.getAsJsonObject("tw_input_1_locked").toString().contains("server_form.tw_input_page"));
        assertNotNull(files.get("textures/twilight/dialog_ui/button_disabled.png"));
        assertFalse(text.contains("@PREFIX@"));
        assertFalse(text.contains("@EXIT@"));
        assertFalse(text.contains("@MARKER@"));
        for (String name : java.util.List.of("button", "button_focus", "button_pressed")) {
            String path = "textures/twilight/dialog_ui/" + name;
            assertEquals(8, ImageIO.read(new ByteArrayInputStream(files.get(path + ".png"))).getWidth());
            assertTrue(files.containsKey(path + ".json"));
        }
    }
}
