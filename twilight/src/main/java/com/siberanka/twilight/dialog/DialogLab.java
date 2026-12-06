/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.geysermc.geyser.api.GeyserApi;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.util.FormImage;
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
        var form=SimpleForm.builder().title(switch(test){
            case "native" -> "Twilight Lab P1";
            case "icon" -> "Twilight Lab Native Icon";
            default -> TEXTURE_TITLE;
        }).content("Tap Done. This is a diagnostic form, not a translated Java dialog.");
        if(test.equals("icon"))form.button("Done",FormImage.Type.PATH,IMAGE);
        else form.button("Done");
        form.validResultHandler(response->{
            int index=response.clickedButtonId();
            log.info("[DialogLab] "+test+" response index="+index);
            connection.sendMessage(index==0?"[DialogLab] Done received (index 0).":"[DialogLab] Unexpected response index "+index);
        }).closedOrInvalidResultHandler(()->log.info("[DialogLab] "+test+" closed or invalid; no action executed"));
        api.sendForm(uuid,form.build());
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
