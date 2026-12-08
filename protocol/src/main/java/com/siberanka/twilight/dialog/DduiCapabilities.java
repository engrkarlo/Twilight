/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.ArrayList;
import java.util.List;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;

/** Read-only check of the negotiated stock codec; never sends a DDUI packet.
 * Registration is necessary, not evidence of custom composition or client rendering. */
public final class DduiCapabilities {
    private DduiCapabilities(){}
    private static final String PREFIX="org.cloudburstmc.protocol.bedrock.packet.";
    private static final List<String> REQUIRED=List.of("ClientboundDataDrivenUIShowScreenPacket",
            "ClientboundDataDrivenUICloseScreenPacket","ClientboundDataStorePacket","ServerboundDataStorePacket");
    public enum Status { CODEC_UNAVAILABLE, MISSING_PACKETS, WIRE_CANDIDATE_VISUAL_UNVERIFIED }
    public record Report(int protocol,Status status,List<String> missing) {
        public Report { missing=List.copyOf(missing); }
    }
    public static Report unavailable(){return new Report(-1,Status.CODEC_UNAVAILABLE,List.of());}
    public static Report inspect(BedrockCodec codec){
        if(codec==null)return unavailable();
        return inspect(codec.getProtocolVersion(), name->{
            try{
                var type=Class.forName(PREFIX+name,false,BedrockPacket.class.getClassLoader()).asSubclass(BedrockPacket.class);
                var definition=codec.getPacketDefinition(type);
                return definition!=null && definition.getSerializer()!=null;
            }catch(ClassNotFoundException|RuntimeException|LinkageError missing){return false;}
        });
    }
    static Report inspect(int protocol,java.util.function.Predicate<String> registered){
        var missing=new ArrayList<String>();
        for(String name:REQUIRED)if(!registered.test(name))missing.add(name);
        return new Report(protocol,missing.isEmpty()?Status.WIRE_CANDIDATE_VISUAL_UNVERIFIED:Status.MISSING_PACKETS,missing);
    }
}
