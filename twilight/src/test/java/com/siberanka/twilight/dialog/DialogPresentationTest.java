package com.siberanka.twilight.dialog;

import java.util.List;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DialogPresentationTest {
    @Test void sevenActionsRemainInOrderAndInlineChildIsDecorated() {
        var nested = NbtMap.builder().putString("type", "minecraft:notice").putString("title", "Next").build();
        var actions = new java.util.ArrayList<NbtMap>();
        for (int i = 0; i < 6; i++) actions.add(NbtMap.builder().putString("label", "Action " + i)
                .putCompound("action", NbtMap.builder().putString("type", "minecraft:run_command").putString("command", "say " + i).build()).build());
        actions.add(NbtMap.builder().putString("label", "Next")
                .putCompound("action", NbtMap.builder().putString("type", "minecraft:show_dialog").putCompound("dialog", nested).build()).build());
        var original = NbtMap.builder().putString("type", "minecraft:multi_action").putString("title", "Seven")
                .putList("actions", NbtType.COMPOUND, actions).build();
        var result = DialogPresentation.decorate(original);
        assertEquals(DialogRoute.MARKER + "Seven", result.getString("title"));
        assertEquals("Seven", result.getString("external_title"));
        var actual = result.getList("actions", NbtType.COMPOUND);
        assertEquals(7, actual.size());
        assertEquals(actions.subList(0, 6), actual.subList(0, 6));
        assertEquals(DialogRoute.MARKER + "Next", actual.get(6).getCompound("action").getCompound("dialog").getString("title"));
        assertEquals("Seven", original.getString("title"));
        assertEquals(result, DialogPresentation.decorate(result));
    }

    @Test void typedInputStaysNativeAndLockedDialogHasItsOwnRoute() {
        var input = NbtMap.builder().putString("type", "minecraft:text").putString("key", "name").build();
        var dialog = NbtMap.builder().putString("type", "minecraft:notice").putString("title", "Input")
                .putList("inputs", NbtType.COMPOUND, List.of(input)).build();
        assertSame(dialog, DialogPresentation.decorate(dialog));
        var locked = NbtMap.builder().putString("type", "minecraft:notice").putString("title", "Locked")
                .putBoolean("can_close_with_escape", false).build();
        assertEquals(DialogRoute.LOCKED + "Locked", DialogPresentation.decorate(locked).getString("title"));
    }
}
