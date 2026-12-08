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
    @Test void rawDefinitionsPreserveKnownPackHolesAndOriginalOrdinals() throws Exception{
        var first=org.cloudburstmc.nbt.NbtMap.builder().putString("title","First").build();
        var last=org.cloudburstmc.nbt.NbtMap.builder().putString("title","Last").build();
        var entries=List.of(new Entry(new RelocatedKey("demo:first"),first),
                new Entry(new RelocatedKey("demo:known"),null),new Entry(new RelocatedKey("demo:last"),last));
        var packet=new Packet(new RelocatedKey("minecraft:dialog"),entries);
        var definitions=RegistryPacketAccess.definitions(packet);
        assertEquals(java.util.Set.of(0,2),definitions.keySet());
        assertSame(first,definitions.get(0));
        assertSame(last,definitions.get(2));
        assertNull(definitions.get(1));
        assertTrue(RegistryPacketAccess.definitions(new Packet(new RelocatedKey("minecraft:item"),entries)).isEmpty());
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
