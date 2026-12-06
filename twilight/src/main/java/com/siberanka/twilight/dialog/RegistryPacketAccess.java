/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;
import java.lang.reflect.Method;
import java.util.List;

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
}
