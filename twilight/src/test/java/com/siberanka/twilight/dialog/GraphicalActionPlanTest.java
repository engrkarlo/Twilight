/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class GraphicalActionPlanTest {
    private static NbtMap button(String label){
        return NbtMap.builder().putString("label",label).putCompound("action",
                NbtMap.builder().putString("type","run_command").putString("command","say "+label).build()).build();
    }
    @Test void keepsOriginalButtonOrderAndCancelSemantics(){
        var yes=button("yes");var no=button("no");var art=button("art");
        var confirmation=NbtMap.builder().putString("type","minecraft:confirmation")
                .putCompound("yes",yes).putCompound("no",no).build();
        var plan=GraphicalActionPlan.resolve(confirmation,List.of(art));
        assertEquals(List.of(yes,no,art),plan.buttons());assertEquals(1,plan.cancelIndex());
        var multi=NbtMap.builder().putString("type","multi_action")
                .putList("actions",NbtType.COMPOUND,List.of(yes)).putCompound("exit_action",no).build();
        plan=GraphicalActionPlan.resolve(multi,List.of(art));
        assertEquals(List.of(yes,art,no),plan.buttons());assertEquals(2,plan.cancelIndex());
        assertSame(no,plan.buttons().getLast());
        var notice=NbtMap.builder().putString("type","notice").putCompound("action",yes).build();
        plan=GraphicalActionPlan.resolve(notice,List.of());
        assertEquals(List.of(yes),plan.buttons());assertEquals(0,plan.cancelIndex());
    }
    @Test void defaultNoticeHasNoInventedAction(){
        var plan=GraphicalActionPlan.resolve(NbtMap.builder().putString("type","notice").build(),List.of());
        assertFalse(plan.buttons().getFirst().containsKey("action"));
        assertEquals("gui.ok",plan.buttons().getFirst().getCompound("label").getString("translate"));
        assertNull(GraphicalActionPlan.resolve(NbtMap.builder().putString("type","server_links").build(),List.of()));
    }
}
