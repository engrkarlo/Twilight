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
