/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;
import io.netty.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.packet.ClientboundCloseFormPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormRequestPacket;
import org.cloudburstmc.protocol.bedrock.packet.ModalFormResponsePacket;

/** Delays only an identical form restored after a submitted Twilight dialog.
 * Geyser owns form IDs and responses. Clear/replacement packets invalidate an unsent restore.
 */
final class DialogFormHandoff extends ChannelDuplexHandler {
    static final String NAME = "twilight-dialog-handoff";
    static final long RESTORE_DELAY_MS = 200;
    private static final Pattern TITLE = Pattern.compile("\"title\"\\s*:\\s*\"(?:§.)*(?:"
            + Pattern.quote(DialogRoute.MARKER) + "|" + Pattern.quote(DialogRoute.LOCKED) + ")");
    private final Logger logger;
    private int visibleId;
    private String visibleData;
    private String submittedData;
    private long submittedAt;
    private BedrockPacketWrapper pending;
    private ChannelPromise pendingPromise;
    private int pendingId;
    private ScheduledFuture<?> timer;

    DialogFormHandoff(Logger logger) { this.logger = logger; }

    @Override public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
        if (message instanceof BedrockPacketWrapper wrapper && wrapper.getPacket() instanceof ModalFormResponsePacket response
                && visibleData != null && response.getFormId() == visibleId) {
            String data = response.getFormData();
            if (data != null && !data.isBlank() && !"null".equals(data.trim())) {
                submittedData = visibleData;
                submittedAt = System.nanoTime();
            } else submittedData = null;
            visibleData = null;
        }
        ctx.fireChannelRead(message);
    }

    @Override public void write(ChannelHandlerContext ctx, Object message, ChannelPromise promise) throws Exception {
        if (message instanceof BedrockPacketWrapper wrapper) {
            if (wrapper.getPacket() instanceof ClientboundCloseFormPacket) {
                discard();
                visibleData = null;
                submittedData = null;
            } else if (wrapper.getPacket() instanceof ModalFormRequestPacket form) {
                String data = form.getFormData();
                if (pending != null && pendingId == form.getFormId()) {
                    // Container-close resend of the same queued form.
                    ReferenceCountUtil.release(wrapper);
                    promise.trySuccess();
                    return;
                }
                discard();
                boolean identical = submittedData != null && submittedData.equals(data)
                        && System.nanoTime() - submittedAt <= TimeUnit.SECONDS.toNanos(1);
                submittedData = null;
                if (identical) {
                    pending = wrapper;
                    pendingPromise = promise;
                    pendingId = form.getFormId();
                    timer = ctx.executor().schedule(() -> deliver(ctx), RESTORE_DELAY_MS, TimeUnit.MILLISECONDS);
                    return;
                }
                remember(form);
            }
        }
        ctx.write(message, promise);
    }

    private void remember(ModalFormRequestPacket form) {
        visibleId = form.getFormId();
        String data = form.getFormData();
        visibleData = data != null && TITLE.matcher(data).find() ? data : null;
    }

    private void deliver(ChannelHandlerContext ctx) {
        if (pending == null) return;
        var wrapper = pending;
        var promise = pendingPromise;
        pending = null;
        pendingPromise = null;
        if (!ctx.channel().isActive()) {
            ReferenceCountUtil.release(wrapper);
            promise.trySuccess();
            return;
        }
        remember((ModalFormRequestPacket) wrapper.getPacket());
        ctx.writeAndFlush(wrapper, promise);
    }

    private void discard() {
        if (pending == null) return;
        if (timer != null) timer.cancel(false);
        ReferenceCountUtil.release(pending);
        pendingPromise.trySuccess();
        pending = null;
        pendingPromise = null;
        logger.fine("Java dialog parity: discarded unsent restored form");
    }

    @Override public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        discard();
        super.channelInactive(ctx);
    }

    @Override public void handlerRemoved(ChannelHandlerContext ctx) {
        if (timer != null) timer.cancel(false);
        deliver(ctx);
    }
}
