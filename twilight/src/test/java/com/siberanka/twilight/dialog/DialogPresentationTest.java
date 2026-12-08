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

    @Test void inlineListMembersKeepTheirExternalTitlesAndReferences() {
        var inline = NbtMap.builder().putString("type", "minecraft:notice").putString("title", "Child").build();
        var reference = NbtMap.builder().putString("", "fixture:registered").build();
        var dialog = NbtMap.builder().putString("type", "minecraft:dialog_list").putString("title", "List")
                .putList("dialogs", NbtType.COMPOUND, List.of(reference, inline)).build();
        var result = DialogPresentation.decorate(dialog);
        var members = result.getList("dialogs", NbtType.COMPOUND);
        assertEquals(reference, members.get(0));
        assertEquals(DialogRoute.MARKER + "Child", members.get(1).getString("title"));
        assertEquals("Child", members.get(1).getString("external_title"));
        assertEquals(inline, dialog.getList("dialogs", NbtType.COMPOUND).get(1));
        var single = dialog.toBuilder().putCompound("dialogs", inline).build();
        assertEquals(DialogRoute.MARKER + "Child", DialogPresentation.decorate(single).getCompound("dialogs").getString("title"));
    }

    @Test void confirmationActionsAndExitRemainUnchanged() {
        var yes = NbtMap.builder().putString("label", "Yes").putCompound("action",
                NbtMap.builder().putString("type", "minecraft:run_command").putString("command", "say yes").build()).build();
        var no = NbtMap.builder().putString("label", "No").build();
        var dialog = NbtMap.builder().putString("type", "minecraft:confirmation").putString("title", "Confirm")
                .putCompound("yes", yes).putCompound("no", no).build();
        var marked = DialogPresentation.decorate(dialog);
        assertEquals(yes, marked.getCompound("yes"));
        assertEquals(no, marked.getCompound("no"));
        assertEquals(DialogRoute.MARKER + "Confirm", marked.getString("title"));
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
