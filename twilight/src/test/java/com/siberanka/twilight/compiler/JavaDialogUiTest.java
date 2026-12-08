package com.siberanka.twilight.compiler;

import com.google.gson.JsonParser;
import com.siberanka.twilight.dialog.DialogRoute;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import static org.junit.jupiter.api.Assertions.*;

class JavaDialogUiTest {
    @Test void factoryUsesOriginalCollectionAndPreservesCustomForms() throws Exception {
        var files = new HashMap<String, byte[]>();
        JavaDialogUi.install(files, null, null);
        var ui = JsonParser.parseString(new String(files.get(DialogRoute.UI), StandardCharsets.UTF_8)).getAsJsonObject();
        var factory = ui.getAsJsonObject("main_screen_content").getAsJsonArray("controls").get(0)
                .getAsJsonObject().getAsJsonObject("server_form_factory").getAsJsonObject("control_ids");
        assertEquals("@server_form.custom_form", factory.get("custom_form").getAsString());
        var actions = ui.getAsJsonObject("tw_dialog_page").getAsJsonArray("controls").get(2)
                .getAsJsonObject().getAsJsonObject("actions");
        assertEquals("form_buttons", actions.get("collection_name").getAsString());
        assertEquals("server_form.tw_dialog_button", actions.getAsJsonObject("factory").get("control_name").getAsString());
        assertTrue(ui.getAsJsonObject("tw_dialog_button").getAsJsonArray("bindings").toString().contains("collection_details"));
        var frame = ui.getAsJsonObject("tw_dialog_open").getAsJsonArray("controls").get(1)
                .getAsJsonObject().getAsJsonObject("dialog_frame");
        assertTrue(frame.getAsJsonArray("controls").get(3).getAsJsonObject().has("close@common.close_button"));
        assertEquals("100%", ui.getAsJsonObject("tw_dialog_button").getAsJsonArray("size").get(0).getAsString());
        assertTrue(files.containsKey(DialogRoute.INDEX));
        for (String name : java.util.List.of("button", "button_focus", "button_pressed", "frame", "shade"))
            assertNotNull(files.get("textures/twilight/dialog/" + name + ".png"));
    }
}
