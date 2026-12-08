/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;
import java.lang.reflect.Method;
import java.util.List;
import java.util.ArrayList;
import org.cloudburstmc.nbt.NbtMap;
import org.geysermc.mcprotocollib.protocol.data.game.RegistryEntry;
import org.geysermc.mcprotocollib.protocol.packet.configuration.clientbound.ClientboundRegistryDataPacket;

/** MCProtocolLib resource keys are relocated by some Geyser builds.
 * Never link a method descriptor containing the compile-time Key class. */
final class RegistryPacketAccess {
    private RegistryPacketAccess(){}
    static Object invoke(Object object,String name) throws ReflectiveOperationException {
        Method method=object.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(object);
    }
    static String key(Object value) throws ReflectiveOperationException {
        if(value instanceof String text)return text;
        if(value==null)return "";
        return String.valueOf(invoke(value,"asString"));
    }
    /** Read-only inspection; never change registry entries or ordinals. */
    static int dialogCount(Object packet) throws ReflectiveOperationException {
        if(!"minecraft:dialog".equals(key(invoke(packet,"getRegistry"))))return -1;
        return ((List<?>)invoke(packet,"getEntries")).size();
    }

    /** Read raw dialog definitions without resolving keys or shifting known-pack holes.
     * Unknown entries must remain unavailable, never borrowed from another ordinal. */
    static java.util.Map<Integer,NbtMap> definitions(Object packet) throws ReflectiveOperationException {
        int count=dialogCount(packet);
        if(count<0 || count>4096)return java.util.Map.of();
        var entries=(List<?>)invoke(packet,"getEntries");
        var result=new java.util.HashMap<Integer,NbtMap>();
        for(int i=0;i<entries.size();i++){
            Object data=invoke(entries.get(i),"getData");
            if(data instanceof NbtMap definition)result.put(i,definition);
        }
        return java.util.Map.copyOf(result);
    }

    /** Rebuild only changed entries. Retain null (known-pack) entries and all numeric IDs. */
    static ClientboundRegistryDataPacket decorate(ClientboundRegistryDataPacket packet) throws ReflectiveOperationException {
        if (dialogCount(packet) < 0) return packet;
        var entries = packet.getEntries();
        List<RegistryEntry> result = null;
        for (int i = 0; i < entries.size(); i++) {
            RegistryEntry entry = entries.get(i);
            if (!(entry.getData() instanceof NbtMap original)) continue;
            NbtMap marked = NormalDialog.decorate(original);
            if (marked == original) continue;
            if (result == null) result = new ArrayList<>(entries);
            result.set(i, EntryCopy.create(entry, marked));
        }
        return result == null ? packet : packet.withEntries(result);
    }

    private static final class EntryCopy {
        // Resolve Key from MCProtocolLib's loader even on platforms that also provide Adventure.
        static final Method ID;
        static final java.lang.reflect.Constructor<RegistryEntry> CONSTRUCTOR;
        static {
            try {
                ID = RegistryEntry.class.getMethod("getId");
                CONSTRUCTOR = RegistryEntry.class.getConstructor(ID.getReturnType(), Object.class);
            } catch (ReflectiveOperationException missing) {
                throw new ExceptionInInitializerError(missing);
            }
        }
        static RegistryEntry create(RegistryEntry entry, NbtMap data) throws ReflectiveOperationException {
            return CONSTRUCTOR.newInstance(ID.invoke(entry), data);
        }
    }
}
