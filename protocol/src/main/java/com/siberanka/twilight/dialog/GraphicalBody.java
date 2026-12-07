/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.JsonParser;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Function;
import java.util.zip.ZipFile;

/** Bounded, presentation-only bitmap runs. Interactive or unsupported content is never flattened. */
public final class GraphicalBody {
    public static final String PATH = "twilight/dialog-scenes.json";
    public static final String PREFIX = "[tw:art:v1:";
    public record Run(String font, String text) {}
    private GraphicalBody() {}

    public static String key(List<Run> runs) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            for (Run run : runs) {
                byte[] font = run.font().getBytes(StandardCharsets.UTF_8);
                byte[] text = run.text().getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(8).putInt(font.length).putInt(text.length).array());
                digest.update(font); digest.update(text);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    public static List<Run> resolve(Object component, Function<String,String> translations) {
        var collector = new Collector(translations);
        try {
            collector.visit(component, "minecraft:default", 0);
            return List.copyOf(collector.runs);
        } catch (IllegalArgumentException rejected) { return List.of(); }
    }
    private static final class Collector {
        final Function<String,String> translations;
        final List<Run> runs = new ArrayList<>();
        int nodes, chars;
        Collector(Function<String,String> translations) { this.translations=translations; }
        void add(String font, String text) {
            if (text.isEmpty()) return;
            if ((chars += text.length()) > 2048 || text.indexOf('\u00a7') >= 0) throw new IllegalArgumentException("text budget");
            if (!runs.isEmpty() && runs.getLast().font().equals(font)) {
                Run old = runs.removeLast(); runs.add(new Run(font, old.text()+text));
            } else runs.add(new Run(font,text));
        }
        void visit(Object value, String font, int depth) {
            if (++nodes > 256 || depth > 16) throw new IllegalArgumentException("component budget");
            if (value instanceof String text) { add(font,text); return; }
            if (value instanceof List<?> list) {
                if (list.isEmpty()) return;
                Object first = unwrap(list.getFirst());
                visit(first,font,depth+1);
                String inherited = first instanceof NbtMap map ? font(map,font) : font;
                for (int i=1;i<list.size();i++) visit(unwrap(list.get(i)),inherited,depth+1);
                return;
            }
            if (!(value instanceof NbtMap map)) throw new IllegalArgumentException("component type");
            if (map.size()==1 && map.containsKey("")) { visit(map.get(""),font,depth+1); return; }
            // Only white, unmodified, noninteractive bitmap text is supported by this renderer.
            for (String field : map.keySet()) {
                if (!Set.of("text","translate","fallback","with","extra","font","color","shadow_color",
                        "bold","italic","underlined","strikethrough","obfuscated","type").contains(field))
                    throw new IllegalArgumentException("unsupported component field");
            }
            for (String style : List.of("bold","italic","underlined","strikethrough","obfuscated"))
                if (map.getBoolean(style,false)) throw new IllegalArgumentException("style");
            if (map.containsKey("color") && !Set.of("white","#ffffff","#FFFFFF").contains(map.getString("color")))
                throw new IllegalArgumentException("color");
            if (map.containsKey("shadow_color") && !(map.get("shadow_color") instanceof Number n && n.intValue()==0))
                throw new IllegalArgumentException("shadow");
            font=font(map,font);
            if (map.get("text") instanceof String literal) add(font,literal);
            else if (map.get("translate") instanceof String key) {
                String translated=translations.apply(key);
                if (translated==null || translated.equals(key)) translated=map.get("fallback") instanceof String fallback ? fallback:null;
                if (translated==null || translated.length()>2048) throw new IllegalArgumentException("translation");
                List<?> args=map.get("with") instanceof List<?> list ? list:List.of();
                var matcher=java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?([s%])").matcher(translated);
                int end=0, implicit=0;
                while(matcher.find()) {
                    String part=translated.substring(end,matcher.start());
                    if(part.indexOf('%')>=0)throw new IllegalArgumentException("format");
                    add(font,part);
                    if(matcher.group(2).equals("%"))add(font,"%");
                    else {
                        int index=matcher.group(1)==null?implicit++:Integer.parseInt(matcher.group(1))-1;
                        if(index<0||index>=args.size())throw new IllegalArgumentException("argument");
                        visit(unwrap(args.get(index)),font,depth+1);
                    }
                    end=matcher.end();
                }
                String tail=translated.substring(end);
                if(tail.indexOf('%')>=0)throw new IllegalArgumentException("format");
                add(font,tail);
            } else throw new IllegalArgumentException("component content");
            if(map.get("extra") instanceof List<?> children)
                for(Object child:children)visit(unwrap(child),font,depth+1);
        }
        Object unwrap(Object v) { return v instanceof NbtMap m && m.size()==1 && m.containsKey("") ? m.get(""):v; }
        String font(NbtMap map,String inherited) {
            String f=map.getString("font",inherited);
            return f.contains(":")?f:"minecraft:"+f;
        }
    }

    /** Only a pack actually built with this scene format may supply matching IDs. */
    public static Set<String> read(Path pack) throws IOException {
        if (pack==null || !Files.isRegularFile(pack)) return Set.of();
        try (var zip=new ZipFile(pack.toFile())) {
            var entry=zip.getEntry(PATH);
            if(entry==null)return Set.of();
            if(entry.getSize()<0||entry.getSize()>128_000)throw new IOException("dialog scene catalog size");
            try(var input=zip.getInputStream(entry)){
                byte[] bytes=input.readNBytes(128_001);
                if(bytes.length>128_000)throw new IOException("dialog scene catalog size");
                var root=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
                if(root.get("format").getAsInt()!=1)return Set.of();
                var keys=new HashSet<String>();
                for(var k:root.getAsJsonArray("keys")){
                    String id=k.getAsString();
                    if(!id.matches("[0-9a-f]{64}")||keys.size()>=384)throw new IOException("invalid dialog scene ID");
                    keys.add(id);
                }
                return Set.copyOf(keys);
            }
        }catch(RuntimeException invalid){throw new IOException("invalid dialog scene catalog",invalid);}
    }

    static NbtMap decorate(NbtMap original, Set<String> scenes, Function<String,String> translations) {
        if(scenes.isEmpty()||!original.getList("inputs",NbtType.COMPOUND).isEmpty())return NormalDialog.decorate(original);
        Object raw=original.get("body");
        NbtMap body;
        if(raw instanceof NbtMap map)body=map;
        else if(raw instanceof List<?> list && list.size()==1 && list.getFirst() instanceof NbtMap map)body=map;
        else return NormalDialog.decorate(original);
        if(!Set.of("plain_message","minecraft:plain_message").contains(body.getString("type")))return NormalDialog.decorate(original);
        List<Run> runs=resolve(body.get("contents"),translations);
        if(runs.isEmpty())return NormalDialog.decorate(original);
        String key=key(runs);
        if(!scenes.contains(key))return NormalDialog.decorate(original);
        var replacement=body.toBuilder().putString("contents",PREFIX+key+"]").build();
        var copy=original.toBuilder();
        if(raw instanceof List<?>)copy.putList("body",NbtType.COMPOUND,List.of(replacement));
        else copy.putCompound("body",replacement);
        NbtMap modified=copy.build();
        NbtMap styled=NormalDialog.decorate(modified);
        // Never send the internal image token to a dialog whose ordinary controls are unsupported.
        if(styled==modified)return NormalDialog.decorate(original);
        Object title=styled.get("title");
        Object tagged;
        if(title instanceof String text && text.startsWith(DialogLayout.PREFIX))
            tagged=artMarker(text);
        else if(title instanceof NbtMap map && map.getString("text").startsWith(DialogLayout.PREFIX))
            tagged=map.toBuilder().putString("text",artMarker(map.getString("text"))).build();
        else return NormalDialog.decorate(original);
        var result=styled.toBuilder();result.put("title",tagged);return result.build();
    }

    public static String artMarker(String value){
        return DialogLayout.PREFIX+"art_"+value.substring(DialogLayout.PREFIX.length());
    }
}
