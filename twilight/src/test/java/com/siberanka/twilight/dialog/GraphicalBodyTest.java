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
    @Test void mixedColorFontInheritanceAndLearningAreBounded(){
        var text=NbtMap.builder().putString("text","Heading").putString("font","minecraft:default")
                .putString("color","#7b613a").build();
        var root=NbtMap.builder().putString("text","A").putString("font","demo:book")
                .putList("extra",NbtType.COMPOUND,List.of(text)).build();
        var runs=GraphicalBody.resolve(root,k->null);
        assertEquals(List.of(new GraphicalBody.Run("demo:book","A"),
                new GraphicalBody.Run("minecraft:default","Heading",0x7b613a)),runs);
        assertNotEquals(GraphicalBody.key(runs),GraphicalBody.key(List.of(
                new GraphicalBody.Run("demo:book","A"),new GraphicalBody.Run("minecraft:default","Heading"))));
        var learner=new SceneLearning();
        assertTrue(learner.observe(runs));assertFalse(learner.observe(runs));
        for(int i=0;i<63;i++)assertTrue(learner.observe(List.of(new GraphicalBody.Run("demo:book","A"+i))));
        assertFalse(learner.observe(List.of(new GraphicalBody.Run("demo:book","overflow"))));
        assertEquals(64,learner.snapshot().size());learner.clear();assertTrue(learner.snapshot().isEmpty());
    }
    @Test void uncompiledSceneCanBeLearnedWithoutChangingNativeFallback(){
        var contents=NbtMap.builder().putString("font","demo:book").putString("text","A").build();
        var body=NbtMap.builder().putString("type","plain_message").putCompound("contents",contents).build();
        var dialog=NbtMap.builder().putString("type","notice").putString("title","Book").putCompound("body",body).build();
        var learner=new SceneLearning();
        assertSame(dialog,GraphicalBody.decorate(dialog,Set.of(),k->null,learner::observe));
        assertEquals(1,learner.snapshot().size());
    }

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

    @Test void sourceArtworkPreservesClickCommandAndOriginalButtonsWithEmptySpacer() {
        var tooltip=NbtMap.builder().putString("action","show_text")
                .putCompound("value",NbtMap.builder().putString("text","Next page").build()).build();
        var click=NbtMap.builder().putString("action","run_command").putString("command","trigger page set 2").build();
        var content=NbtMap.builder().putString("font","demo:book").putString("text","A")
                .putCompound("hover_event",tooltip).putCompound("click_event",click).build();
        var body=NbtMap.builder().putString("type","plain_message").putCompound("contents",content).build();
        var spacer=NbtMap.builder().putString("type","plain_message").putInt("width",1)
                .putString("contents","").build();
        var done=NbtMap.builder().putString("label","Done").build();
        var dialog=NbtMap.builder().putString("type","multi_action").putString("title","Book")
                .putString("after_action","none").putList("body",NbtType.COMPOUND,List.of(body,spacer))
                .putList("actions",NbtType.COMPOUND,List.of(done)).build();
        String key=GraphicalBody.key(List.of(new GraphicalBody.Run("demo:book","A")));
        var result=GraphicalBody.decorate(dialog,Set.of(key),k->null);
        var actions=result.getList("actions",NbtType.COMPOUND);
        assertEquals(2,actions.size());assertEquals(done,actions.getFirst());
        assertEquals("Next page",actions.getLast().getString("label"));
        assertEquals("trigger page set 2",actions.getLast().getCompound("action").getString("command"));
        assertEquals("none",result.getString("after_action"));
        assertEquals(1,result.getList("body",NbtType.COMPOUND).size());
        assertEquals(1,dialog.getList("actions",NbtType.COMPOUND).size());
        var unsupported=dialog.toBuilder().putString("after_action","close").build();
        assertSame(unsupported,GraphicalBody.decorate(unsupported,Set.of(key),k->null));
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
