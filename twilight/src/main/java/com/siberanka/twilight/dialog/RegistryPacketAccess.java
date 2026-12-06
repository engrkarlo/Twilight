/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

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
    static Object rewrite(Object packet,UnaryOperator<Object> replace) throws ReflectiveOperationException {
        if(!"minecraft:dialog".equals(key(invoke(packet,"getRegistry"))))return packet;
        List<?> original=(List<?>)invoke(packet,"getEntries");
        List<Object> entries=new ArrayList<>(original.size());
        int changed=0;
        for(Object entry:original){
            Object data=invoke(entry,"getData");
            Object replacement=changed<512?replace.apply(data):data;
            if(replacement==data||replacement==null){entries.add(entry);continue;}
            Method id=entry.getClass().getMethod("getId");
            Method payload=entry.getClass().getMethod("getData");
            id.setAccessible(true);
            var constructor=entry.getClass().getDeclaredConstructor(id.getReturnType(),payload.getReturnType());
            constructor.setAccessible(true);
            entries.add(constructor.newInstance(id.invoke(entry),replacement));
            changed++;
        }
        if(changed==0)return packet;
        Method withEntries=packet.getClass().getMethod("withEntries",List.class);
        withEntries.setAccessible(true);
        return withEntries.invoke(packet,entries);
    }
}
