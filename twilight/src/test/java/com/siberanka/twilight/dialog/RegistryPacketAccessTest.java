/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class RegistryPacketAccessTest {
    record RelocatedKey(String value){public String asString(){return value;}}
    record Entry(RelocatedKey id,Object data){
        public RelocatedKey getId(){return id;}
        public Object getData(){return data;}
    }
    record Packet(RelocatedKey registry,List<Entry> entries){
        public RelocatedKey getRegistry(){return registry;}
        public List<Entry> getEntries(){return entries;}
        public Packet withEntries(List<Entry> entries){return new Packet(registry,entries);}
    }
    @Test void rewritesWithoutLinkingToAdventureKey() throws Exception{
        var key=new RelocatedKey("demo:menu");
        var untouched=new Entry(new RelocatedKey("demo:untouched"),null);
        var source=new Packet(new RelocatedKey("minecraft:dialog"),List.of(new Entry(key,"original"),untouched));
        var result=(Packet)RegistryPacketAccess.rewrite(source,data->"original".equals(data)?"replacement":data);
        assertSame(key,result.entries().getFirst().id());
        assertEquals("replacement",result.entries().getFirst().data());
        assertSame(untouched,result.entries().getLast());
        assertEquals("original",source.entries().getFirst().data());
        var biome=new Packet(new RelocatedKey("minecraft:worldgen/biome"),source.entries());
        assertSame(biome,RegistryPacketAccess.rewrite(biome,data->fail("not a dialog registry")));
    }
}
