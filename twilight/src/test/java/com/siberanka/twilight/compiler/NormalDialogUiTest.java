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
    @Test void normalPackRoutesBothFormTypesAndSharesTheWireMarkers() throws Exception {
        var files = new HashMap<String, byte[]>();
        NormalDialogUi.install(files);
        var text = new String(files.get(NormalDialogUi.PATH), StandardCharsets.UTF_8);
        var ui = JsonParser.parseString(text).getAsJsonObject();
        var factories = ui.getAsJsonObject("main_screen_content").getAsJsonArray("controls");
        assertEquals(1, factories.size());
        var routes = factories.get(0).getAsJsonObject().getAsJsonObject("server_form_factory").getAsJsonObject("control_ids");
        assertEquals("@server_form.tw_simple", routes.get("long_form").getAsString());
        assertEquals("@server_form.tw_inputs", routes.get("custom_form").getAsString());
        assertEquals("server_form.custom_form_panel", ui.getAsJsonObject("tw_inputs@server_form.tw_frame").get("$tw_content").getAsString());
        var rows = ui.getAsJsonObject("tw_page").getAsJsonArray("controls");
        for (int n = 1; n <= DialogLayout.MAX_COLUMNS; n++) {
            var grid = rows.get(n + 1).getAsJsonObject().getAsJsonObject("columns_" + n + "@server_form.tw_grid");
            assertTrue(grid.get("$tw_show_grid").getAsString().contains(DialogLayout.marker(n)));
        }
        assertFalse(text.contains("@PREFIX@"));
        assertFalse(text.contains("@EXIT@"));
        assertFalse(text.contains("@FOOTER@"));
        for (String name : java.util.List.of("button", "button_focus", "button_pressed")) {
            String path = "textures/twilight/dialog_ui/" + name;
            assertEquals(8, ImageIO.read(new ByteArrayInputStream(files.get(path + ".png"))).getWidth());
            assertTrue(files.containsKey(path + ".json"));
        }
    }
}
