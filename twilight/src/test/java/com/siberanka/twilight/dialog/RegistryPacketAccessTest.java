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
    }
    @Test void observesRelocatedRegistryWithoutChangingEntries() throws Exception{
        var entry=new Entry(new RelocatedKey("demo:menu"),"original");
        var source=new Packet(new RelocatedKey("minecraft:dialog"),List.of(entry));
        assertEquals(1,RegistryPacketAccess.dialogCount(source));
        assertSame(entry,source.entries().getFirst());
        assertEquals("original",entry.data());
        assertEquals(-1,RegistryPacketAccess.dialogCount(new Packet(new RelocatedKey("minecraft:worldgen/biome"),source.entries())));
    }
}
