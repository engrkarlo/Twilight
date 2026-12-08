package com.siberanka.twilight.dialog;

import io.netty.channel.embedded.EmbeddedChannel;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.packet.*;
import org.junit.jupiter.api.Test;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;

class DialogFormHandoffTest {
    private static final String BODY = "{\"type\":\"form\",\"title\":\"" + DialogRoute.MARKER + "Test\",\"content\":\"\",\"buttons\":[]}";
    private static BedrockPacketWrapper wrap(BedrockPacket packet) {
        return BedrockPacketWrapper.create(0, 0, 0, packet, null);
    }
    private static void form(EmbeddedChannel ch, int id, String data) {
        var form = new ModalFormRequestPacket();
        form.setFormId(id);
        form.setFormData(data);
        ch.writeOutbound(wrap(form));
    }
    private static void respond(EmbeddedChannel ch, int id) {
        var response = new ModalFormResponsePacket();
        response.setFormId(id);
        response.setFormData("0");
        ch.writeInbound(wrap(response));
        ((BedrockPacketWrapper) ch.readInbound()).release();
    }
    private static void assertForm(EmbeddedChannel ch, int id) {
        var wrapper = (BedrockPacketWrapper) ch.readOutbound();
        assertNotNull(wrapper);
        try { assertEquals(id, ((ModalFormRequestPacket) wrapper.getPacket()).getFormId()); }
        finally { wrapper.release(); }
    }

    @Test void clearCancelsIdenticalRestoreButNewPagePasses() {
        var ch = new EmbeddedChannel(new DialogFormHandoff(Logger.getAnonymousLogger()));
        try {
            form(ch, 1, BODY);
            assertForm(ch, 1);
            respond(ch, 1);
            form(ch, 2, BODY);
            assertNull(ch.readOutbound());
            ch.writeOutbound(wrap(new ClientboundCloseFormPacket()));
            ((BedrockPacketWrapper) ch.readOutbound()).release();
            ch.advanceTimeBy(250, TimeUnit.MILLISECONDS);
            ch.runScheduledPendingTasks();
            assertNull(ch.readOutbound());
            form(ch, 3, BODY);
            assertForm(ch, 3);
            respond(ch, 3);
            form(ch, 4, BODY);
            form(ch, 5, BODY.replace("Test", "Next"));
            assertForm(ch, 5);
            ch.advanceTimeBy(250, TimeUnit.MILLISECONDS);
            ch.runScheduledPendingTasks();
            assertNull(ch.readOutbound());
        } finally { ch.finishAndReleaseAll(); }
    }

    @Test void noneActionRestoresWhenServerDoesNotReplaceAndOrdinaryFormsPass() {
        var ch = new EmbeddedChannel(new DialogFormHandoff(Logger.getAnonymousLogger()));
        try {
            form(ch, 1, BODY);
            assertForm(ch, 1);
            respond(ch, 1);
            form(ch, 2, BODY);
            form(ch, 2, BODY);
            assertNull(ch.readOutbound());
            ch.advanceTimeBy(250, TimeUnit.MILLISECONDS);
            ch.runScheduledPendingTasks();
            assertForm(ch, 2);
            String nativeBody = BODY.replace(DialogRoute.MARKER, "");
            form(ch, 3, nativeBody);
            assertForm(ch, 3);
            respond(ch, 3);
            form(ch, 4, nativeBody);
            assertForm(ch, 4);
        } finally { ch.finishAndReleaseAll(); }
    }
}
