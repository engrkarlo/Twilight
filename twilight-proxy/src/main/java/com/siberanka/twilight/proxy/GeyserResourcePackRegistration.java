/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.proxy;

import org.geysermc.geyser.api.pack.ResourcePack;

import java.lang.reflect.Array;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Bridges the resource-pack registration API change without linking TwilightProxy to either
 * return-type/signature variant at the call site.
 *
 * Older Geyser 2.x versions expose {@code boolean register(ResourcePack)}. Newer versions
 * expose {@code void register(ResourcePack, ResourcePackOption<?>...)}. The JVM includes
 * return types and parameter arrays in method descriptors, so a direct invocation compiled
 * against one variant can fail with NoSuchMethodError on the other. Reflection deliberately
 * resolves the method by its public API declaration and ignores the old boolean result.
 */
final class GeyserResourcePackRegistration {
    private GeyserResourcePackRegistration() {
    }

    static void register(Class<?> eventApi, Object event, ResourcePack pack) {
        Method register = Arrays.stream(eventApi.getMethods())
                .filter(method -> method.getName().equals("register"))
                .filter(method -> {
                    Class<?>[] parameters = method.getParameterTypes();
                    return parameters.length == 1 && parameters[0] == ResourcePack.class
                            || parameters.length == 2 && parameters[0] == ResourcePack.class
                            && parameters[1].isArray() && method.isVarArgs();
                })
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Geyser does not expose a supported resource-pack registration method on "
                                + eventApi.getName()));

        try {
            Class<?>[] parameters = register.getParameterTypes();
            if (parameters.length == 1) {
                register.invoke(event, pack);
            } else {
                Object noOptions = Array.newInstance(parameters[1].getComponentType(), 0);
                register.invoke(event, pack, noOptions);
            }
        } catch (IllegalAccessException failure) {
            throw new IllegalStateException("Could not access Geyser's resource-pack registration method", failure);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException("Geyser could not register Twilight's resource pack", cause);
        }
    }
}
