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

/** P1/P2/P3 fixtures only. No Java dialog interception or packet manipulation. */
public final class DialogLab {
    public static final String TEXTURE_TITLE="Twilight Lab P2 r1";
    public static final String IMAGE="textures/dialog_lab_p2/page";
    public static final String LAYOUT_TITLE="Twilight Lab P3 r1";
    private static final java.util.List<String> SLOTS=java.util.List.of("Tomato","Cornbread","Fried Rice","Carrot Cake","Previous","Next","Done");
    private DialogLab(){}
    public static String open(UUID uuid,String test,Logger log){
        if(!java.util.Set.of("native","icon","texture","layout","indices").contains(test))return "Usage: /twilight dialogtest <native|icon|texture|layout|indices|status>";
        var api=GeyserApi.api();
        var connection=api.connectionByUuid(uuid);
        if(connection==null)return "This command requires a connected local Bedrock player.";
        String title=switch(test){
            case "native" -> "Twilight Lab P1";
            case "icon" -> "Twilight Lab Native Icon";
            case "layout" -> LAYOUT_TITLE;
            case "indices" -> "Twilight Lab P3 Native Indices";
            default -> TEXTURE_TITLE;
        };
        try {
            boolean multi=test.equals("layout")||test.equals("indices");
            var labels=multi?SLOTS:java.util.List.of("Done");
            var buttons=labels.stream().map(label->new RuntimeFormAccess.Button(label,test.equals("icon")?IMAGE:null)).toList();
            boolean accepted=RuntimeFormAccess.sendButtons(GeyserApi.class,api,uuid,title,
                    multi?"Tap a book target. Native fallback list below. Reopen for each test.":"Tap Done. This is a diagnostic form, not a translated Java dialog.",
                    buttons,index->{
                        if(index<0||index>=labels.size()){
                            log.warning("[DialogLab] "+test+" unexpected response index="+index);
                            connection.sendMessage("[DialogLab] Unexpected response index "+index);
                            return;
                        }
                        String label=labels.get(index);
                        log.info("[DialogLab] "+test+" response index="+index+" label="+label);
                        connection.sendMessage("[DialogLab] "+label+" received (index "+index+").");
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
