package com.siberanka.twilight.dialog;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DduiCapabilitiesTest {
    @Test void incompleteRegistrationDoesNotEnableTransport(){
        var report=DduiCapabilities.inspect(975,name->!name.equals("ServerboundDataStorePacket"));
        assertEquals(DduiCapabilities.Status.MISSING_PACKETS,report.status());
        assertEquals(java.util.List.of("ServerboundDataStorePacket"),report.missing());
    }
    @Test void completeRegistrationIsOnlyACandidate(){
        var report=DduiCapabilities.inspect(975,name->true);
        assertEquals(DduiCapabilities.Status.WIRE_CANDIDATE_VISUAL_UNVERIFIED,report.status());
        assertTrue(report.missing().isEmpty());
    }
    @Test void absentCodecFailsClosed(){
        assertEquals(DduiCapabilities.Status.CODEC_UNAVAILABLE,DduiCapabilities.inspect(null).status());
    }
}
