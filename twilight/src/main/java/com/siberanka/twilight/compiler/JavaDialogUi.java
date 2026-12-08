/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.compiler;

import com.siberanka.twilight.dialog.DialogRoute;
import com.siberanka.twilight.source.ResourceIndex;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;

/** Smallest client-side renderer: one scrolling factory list, no synthetic response slots. */
final class JavaDialogUi {
    static void install(Map<String, byte[]> files, ResourceIndex resources, VanillaAssetCache vanilla) throws IOException {
        try (var input = JavaDialogUi.class.getResourceAsStream("/dialog-parity/server_form.json")) {
            if (input == null) throw new IOException("Missing dialog UI");
            files.put(DialogRoute.UI, input.readAllBytes());
        }
        sprite(files, resources, vanilla, "button", "button", 0xff555555, 0xff181818, 0xffaaaaaa);
        sprite(files, resources, vanilla, "button_highlighted", "button_focus", 0xff777777, 0xffffffff, 0xffaaaaaa);
        sprite(files, resources, vanilla, "button_highlighted", "button_pressed", 0xff444444, 0xffffffff, 0xff777777);
        files.put("textures/twilight/dialog/shade.png", panel(1, 1, 0x78000000, 0x78000000, 0x78000000));
        files.put("textures/twilight/dialog/frame.png", panel(280, 200, 0xee202020, 0xff888888, 0xff444444));
        files.put(DialogRoute.INDEX, "{\"revision\":1,\"layout\":\"factory-list\"}".getBytes(StandardCharsets.UTF_8));
    }

    private static void sprite(Map<String, byte[]> files, ResourceIndex resources, VanillaAssetCache vanilla,
                               String name, String output, int fill, int edge, int highlight) throws IOException {
        String asset = "assets/minecraft/textures/gui/sprites/widget/" + name + ".png";
        byte[] bytes = null;
        try {
            var override = resources == null ? null : resources.find(asset).orElse(null);
            if (override != null && override.size() <= 1_000_000) bytes = override.readBytes(1_000_000);
            else if (override == null && vanilla != null) bytes = vanilla.readTexture(asset).orElse(null);
            if (bytes != null && bytes.length <= 1_000_000) {
                var decoded = ImageIO.read(new ByteArrayInputStream(bytes));
                if (decoded != null && decoded.getWidth() <= 1024 && decoded.getHeight() <= 1024) {
                    files.put("textures/twilight/dialog/" + output + ".png", bytes);
                    return;
                }
            }
        } catch (IOException | RuntimeException invalid) {
            // A missing/invalid sprite never removes the interactive button.
        }
        files.put("textures/twilight/dialog/" + output + ".png", panel(252, 22, fill, edge, highlight));
    }

    private static byte[] panel(int width, int height, int fill, int edge, int highlight) throws IOException {
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++)
            image.setRGB(x, y, x == 0 || y == 0 ? highlight : x == width - 1 || y == height - 1 ? edge : fill);
        return TextureSet.png(image);
    }

    private JavaDialogUi() {}
}
