package com.siberanka.twilight.proxy;

import org.geysermc.geyser.api.pack.ResourcePack;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeyserResourcePackRegistrationTest {
    @Test
    void supportsTheLegacyBooleanRegistrationMethod() {
        LegacyEvent event = new LegacyEvent();

        GeyserResourcePackRegistration.register(LegacyEvent.class, event, null);

        assertTrue(event.registered);
    }

    @Test
    void supportsTheCurrentVoidRegistrationMethodWithOptionalArguments() {
        CurrentEvent event = new CurrentEvent();

        GeyserResourcePackRegistration.register(CurrentEvent.class, event, null);

        assertTrue(event.registered);
        assertNotNull(event.options);
        assertEquals(0, event.options.length);
    }

    @Test
    void propagatesRegistrationFailuresInsteadOfSilentlyIgnoringThem() {
        FailingEvent event = new FailingEvent();

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> GeyserResourcePackRegistration.register(FailingEvent.class, event, null));

        assertEquals("pack rejected", failure.getMessage());
    }

    @Test
    void reportsUnsupportedApiSignaturesClearly() {
        assertThrows(IllegalStateException.class,
                () -> GeyserResourcePackRegistration.register(UnsupportedEvent.class, new UnsupportedEvent(), null));
    }

    public static final class LegacyEvent {
        boolean registered;

        public boolean register(ResourcePack pack) {
            registered = true;
            return true;
        }
    }

    public static final class CurrentEvent {
        boolean registered;
        Object[] options;

        public void register(ResourcePack pack, Object... options) {
            registered = true;
            this.options = options;
        }
    }

    public static final class FailingEvent {
        public void register(ResourcePack pack, Object... options) {
            throw new IllegalArgumentException("pack rejected");
        }
    }

    public static final class UnsupportedEvent {
        public void register(String ignored) {
        }
    }
}
