/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.geysermc.geyser.api.GeyserApi;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import java.util.logging.Logger;

/** P1/P2 fixtures only. No Java dialog interception or packet manipulation. */
public final class DialogLab {
    public static final String TEXTURE_TITLE="Twilight Lab P2 r1";
    public static final String IMAGE="textures/dialog_lab_p2/page";
    private DialogLab(){}
    public static String open(UUID uuid,String test,Logger log){
        if(!java.util.Set.of("native","icon","texture").contains(test))return "Usage: /twilight dialogtest <native|icon|texture|status>";
        var api=GeyserApi.api();
        var connection=api.connectionByUuid(uuid);
        if(connection==null)return "This command requires a connected local Bedrock player.";
        String title=switch(test){
            case "native" -> "Twilight Lab P1";
            case "icon" -> "Twilight Lab Native Icon";
            default -> TEXTURE_TITLE;
        };
        try {
            boolean accepted=RuntimeFormAccess.send(GeyserApi.class,api,uuid,title,
                    "Tap Done. This is a diagnostic form, not a translated Java dialog.",
                    test.equals("icon")?IMAGE:null,index->{
                        log.info("[DialogLab] "+test+" response index="+index);
                        connection.sendMessage(index==0?"[DialogLab] Done received (index 0).":"[DialogLab] Unexpected response index "+index);
                    },()->log.info("[DialogLab] "+test+" closed or invalid; no action executed"),
                    failure->log.log(java.util.logging.Level.WARNING,"[DialogLab] response inspection failed",failure));
            if(!accepted)return "Geyser rejected the diagnostic form request.";
        }catch(ReflectiveOperationException failure){
            throw new IllegalStateException("Could not access Geyser's own Cumulus form API",failure);
        }
        log.info("[DialogLab] "+test+" requested; rendering requires client verification");
        return null;
    }

    public static String packStatus(Path path) throws IOException{
        if(!Files.isRegularFile(path))return "Lab pack missing: "+path.getFileName()+" (install in Geyser packs and restart).";
        if(Files.size(path)>2_000_000)return "Unexpectedly large lab pack; verify the file.";
        try{
            byte[] bytes=Files.readAllBytes(path);
            return "Lab pack on disk: "+path.getFileName()+" SHA-256 "+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))+"; client load not verified.";
        }catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
}
