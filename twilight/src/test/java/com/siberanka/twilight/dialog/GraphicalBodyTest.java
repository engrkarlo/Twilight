/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GraphicalBodyTest {
    @Test void resolvesInheritedFontsAndNestedTranslationArguments() {
        var arg=NbtMap.builder().putString("translate","inner").build();
        var root=NbtMap.builder().putString("font","demo:book").putString("translate","outer")
                .putList("with",NbtType.COMPOUND,List.of(arg)).build();
        var dictionary=Map.of("outer","A%1$sC","inner","B");
        assertEquals(List.of(new GraphicalBody.Run("demo:book","ABC")),GraphicalBody.resolve(root,dictionary::get));
        assertTrue(GraphicalBody.resolve(root,k->null).isEmpty());
        var clicked=root.toBuilder().putCompound("click_event",NbtMap.builder().putString("action","run_command").build()).build();
        assertTrue(GraphicalBody.resolve(clicked,dictionary::get).isEmpty());
    }

    @Test void exactSceneMatchRetainsNativeActionAndUnsupportedContentFallsBack() {
        var content=NbtMap.builder().putString("font","demo:book").putString("text","A").build();
        var body=NbtMap.builder().putString("type","minecraft:plain_message").putCompound("contents",content).build();
        var action=NbtMap.builder().putString("type","minecraft:run_command").putString("command","/me ok").build();
        var button=NbtMap.builder().putString("label","Done").putCompound("action",action).build();
        var dialog=NbtMap.builder().putString("type","minecraft:notice").putString("title","Artwork")
                .putCompound("body",body).putCompound("action",button).build();
        String key=GraphicalBody.key(List.of(new GraphicalBody.Run("demo:book","A")));
        var marked=GraphicalBody.decorate(dialog,Set.of(key),k->null);
        assertEquals(GraphicalBody.PREFIX+key+"]",marked.getCompound("body").getString("contents"));
        assertEquals(GraphicalBody.artMarker(DialogLayout.footerMarker(1))+"Artwork",marked.getString("title"));
        assertEquals(button,marked.getCompound("action"));
        assertEquals(content,dialog.getCompound("body").getCompound("contents"));
        assertSame(dialog,GraphicalBody.decorate(dialog,Set.of("other"),k->null));
        var hover=content.toBuilder().putCompound("hover_event",NbtMap.builder().putString("action","show_text").build()).build();
        var interactive=dialog.toBuilder().putCompound("body",body.toBuilder().putCompound("contents",hover).build()).build();
        assertSame(interactive,GraphicalBody.decorate(interactive,Set.of(key),k->null));
    }
}
