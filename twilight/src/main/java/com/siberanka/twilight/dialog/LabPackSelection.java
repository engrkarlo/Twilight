/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Recognize the supported download/install names without silently choosing duplicate packs. */
public final class LabPackSelection {
    private LabPackSelection(){}
    public static List<Path> present(Path directory){
        return List.of("dialog-lab-p5.zip","dialog-lab-p4.zip","dialog-lab-p4-r2.zip",
            "dialog-lab-p3.zip","dialog-lab-p3-r2.zip","dialog-lab-p2.zip").stream()
            .map(directory::resolve).filter(Files::isRegularFile).toList();
    }
    public static boolean supports(Path path,int phase){
        String n=path.getFileName().toString();
        return n.equals("dialog-lab-p5.zip")&&phase<=5 ||
            (n.equals("dialog-lab-p4.zip")||n.equals("dialog-lab-p4-r2.zip"))&&phase<=4 ||
            (n.equals("dialog-lab-p3.zip")||n.equals("dialog-lab-p3-r2.zip"))&&phase<=3 ||
            n.equals("dialog-lab-p2.zip")&&phase<=2;
    }
}
