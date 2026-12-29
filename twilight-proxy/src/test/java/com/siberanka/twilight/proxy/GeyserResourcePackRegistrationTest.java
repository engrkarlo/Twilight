package com.siberanka.twilight.proxy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeyserResourcePackRegistrationTest {
    @Test
    void supportsTheLegacyBooleanRegistrationMethod() {
        LegacyEvent event = new LegacyEvent();

        GeyserResourcePackRegistration.register(LegacyEvent.class, String.class, event, "pack");

        assertTrue(event.registered);
    }

    @Test
    void supportsTheCurrentVoidRegistrationMethodWithOptionalArguments() {
        CurrentEvent event = new CurrentEvent();

        GeyserResourcePackRegistration.register(CurrentEvent.class, String.class, event, "pack");

        assertTrue(event.registered);
        assertNotNull(event.options);
        assertEquals(0, event.options.length);
    }

    @Test
    void propagatesRegistrationFailuresInsteadOfSilentlyIgnoringThem() {
        FailingEvent event = new FailingEvent();

        IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                () -> GeyserResourcePackRegistration.register(FailingEvent.class, String.class, event, "pack"));

        assertEquals("pack rejected", failure.getMessage());
    }

    @Test
    void reportsUnsupportedApiSignaturesClearly() {
        assertThrows(IllegalStateException.class,
                () -> GeyserResourcePackRegistration.register(UnsupportedEvent.class, String.class, new UnsupportedEvent(), "pack"));
    }

    public static final class LegacyEvent {
        boolean registered;

        public boolean register(String pack) {
            registered = true;
            return true;
        }
    }

    public static final class CurrentEvent {
        boolean registered;
        Object[] options;

        public void register(String pack, Object... options) {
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
