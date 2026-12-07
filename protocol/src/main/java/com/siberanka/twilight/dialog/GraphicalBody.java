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
    public record Run(String font, String text, int rgb) {
        public Run(String font,String text){this(font,text,0xffffff);}
    }
    private GraphicalBody() {}

    public static String key(List<Run> runs) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            // Keep existing white-only IDs stable for the accepted front covers.
            boolean colored=runs.stream().anyMatch(r->r.rgb()!=0xffffff);
            if(colored)digest.update((byte)0xff);
            for (Run run : runs) {
                if(colored)digest.update(java.nio.ByteBuffer.allocate(4).putInt(run.rgb()).array());
                byte[] font = run.font().getBytes(StandardCharsets.UTF_8);
                byte[] text = run.text().getBytes(StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(8).putInt(font.length).putInt(text.length).array());
                digest.update(font); digest.update(text);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    public static List<Run> resolve(Object component, Function<String,String> translations) {
        var result = collect(component,translations,false);
        return result==null?List.of():result.runs();
    }

    public record Artwork(List<Run> runs, List<NbtMap> actions) {}

    /** Used by the source compiler and inline runtime; commands come only from the real
     * component. A tooltip becomes the action label, never a command supplied by the pack. */
    public static Artwork resolveArtwork(Object component, Function<String,String> translations) {
        return collect(component,translations,true);
    }

    private static Artwork collect(Object component, Function<String,String> translations,boolean events) {
        var collector = new Collector(translations,events);
        try {
            collector.visit(component,"minecraft:default",0xffffff,0);
            return new Artwork(List.copyOf(collector.runs),List.copyOf(collector.actions.values()));
        } catch (IllegalArgumentException rejected) { return null; }
    }
    private static final class Collector {
        final Function<String,String> translations;
        final List<Run> runs = new ArrayList<>();
        final Map<String,NbtMap> actions=new LinkedHashMap<>();
        final boolean events;
        int nodes, chars;
        Collector(Function<String,String> translations,boolean events) { this.translations=translations;this.events=events; }
        void add(String font, String text,int rgb) {
            if (text.isEmpty()) return;
            if ((chars += text.length()) > 2048 || text.indexOf('\u00a7') >= 0) throw new IllegalArgumentException("text budget");
            if (!runs.isEmpty() && runs.getLast().font().equals(font) && runs.getLast().rgb()==rgb) {
                Run old = runs.removeLast(); runs.add(new Run(font, old.text()+text,rgb));
            } else runs.add(new Run(font,text,rgb));
        }
        void visit(Object value, String font,int rgb,int depth) {
            if (++nodes > 256 || depth > 16) throw new IllegalArgumentException("component budget");
            if (value instanceof String text) { add(font,text,rgb); return; }
            if (value instanceof List<?> list) {
                if (list.isEmpty()) return;
                Object first = unwrap(list.getFirst());
                visit(first,font,rgb,depth+1);
                String inherited = first instanceof NbtMap map ? font(map,font) : font;
                for (int i=1;i<list.size();i++) visit(unwrap(list.get(i)),inherited,first instanceof NbtMap map ? color(map,rgb) : rgb,depth+1);
                return;
            }
            if (!(value instanceof NbtMap map)) throw new IllegalArgumentException("component type");
            if (map.size()==1 && map.containsKey("")) { visit(map.get(""),font,rgb,depth+1); return; }
            // Only supported solid colors and unmodified bitmap text are rendered.
            for (String field : map.keySet()) {
                if (!Set.of("text","translate","fallback","with","extra","font","color","shadow_color",
                        "bold","italic","underlined","strikethrough","obfuscated","type").contains(field)
                        && !(events && Set.of("click_event","hover_event").contains(field)))
                    throw new IllegalArgumentException("unsupported component field");
            }
            for (String style : List.of("bold","italic","underlined","strikethrough","obfuscated"))
                if (map.getBoolean(style,false)) throw new IllegalArgumentException("style");
            rgb=color(map,rgb);
            if (map.containsKey("shadow_color") && !(map.get("shadow_color") instanceof Number n && n.intValue()==0))
                throw new IllegalArgumentException("shadow");
            if(events) collectEvent(map);
            font=font(map,font);
            if (map.get("text") instanceof String literal) add(font,literal,rgb);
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
                    add(font,part,rgb);
                    if(matcher.group(2).equals("%"))add(font,"%",rgb);
                    else {
                        int index=matcher.group(1)==null?implicit++:Integer.parseInt(matcher.group(1))-1;
                        if(index<0||index>=args.size())throw new IllegalArgumentException("argument");
                        visit(unwrap(args.get(index)),font,rgb,depth+1);
                    }
                    end=matcher.end();
                }
                String tail=translated.substring(end);
                if(tail.indexOf('%')>=0)throw new IllegalArgumentException("format");
                add(font,tail,rgb);
            } else throw new IllegalArgumentException("component content");
            if(map.get("extra") instanceof List<?> children)
                for(Object child:children)visit(unwrap(child),font,rgb,depth+1);
        }
        void collectEvent(NbtMap map) {
            Object label=null;
            if(map.containsKey("hover_event")){
                if(!(map.get("hover_event") instanceof NbtMap hover)
                        || !Set.of("show_text","minecraft:show_text").contains(hover.getString("action")))
                    throw new IllegalArgumentException("hover event");
                label=hover.get("value");
                if(label==null)label=hover.get("contents");
                if(label==null)throw new IllegalArgumentException("missing hover text");
            }
            if(!map.containsKey("click_event"))return;
            if(!(map.get("click_event") instanceof NbtMap click)
                    || !Set.of("run_command","minecraft:run_command").contains(click.getString("action")))
                throw new IllegalArgumentException("click event");
            String command=click.getString("command");
            if(command.isBlank()||command.length()>2048||command.indexOf('\n')>=0||command.indexOf('\r')>=0)
                throw new IllegalArgumentException("click command");
            if(actions.containsKey(command))return;
            if(actions.size()>=16)throw new IllegalArgumentException("click budget");
            // Only preserve a simple literal or translation as a visible label. Never allow
            // a tooltip to introduce a new action, layout marker, or custom font.
            String caption="Action "+(actions.size()+1);
            if(label instanceof String text && !text.isBlank())caption=text;
            else if(label instanceof NbtMap text) {
                if(text.get("text") instanceof String literal && !literal.isBlank())caption=literal;
                else if(text.get("translate") instanceof String key) {
                    String translated=translations.apply(key);
                    if(translated!=null&&!translated.isBlank())caption=translated;
                }
            }
            if(caption.length()>128||caption.contains("[tw:")||caption.indexOf('\u00a7')>=0)
                caption="Action "+(actions.size()+1);
            actions.put(command,NbtMap.builder().putString("label",caption)
                    .putCompound("action",NbtMap.builder().putString("type","minecraft:run_command")
                            .putString("command",command).build()).build());
        }
        Object unwrap(Object v) { return v instanceof NbtMap m && m.size()==1 && m.containsKey("") ? m.get(""):v; }
        int color(NbtMap map,int inherited){
            if(!map.containsKey("color"))return inherited;
            String value=map.getString("color");
            if(value.matches("#[0-9a-fA-F]{6}"))return Integer.parseInt(value.substring(1),16);
            return switch(value){
                case "black"->0; case "dark_blue"->0x0000aa; case "dark_green"->0x00aa00;
                case "dark_aqua"->0x00aaaa; case "dark_red"->0xaa0000; case "dark_purple"->0xaa00aa;
                case "gold"->0xffaa00; case "gray"->0xaaaaaa; case "dark_gray"->0x555555;
                case "blue"->0x5555ff; case "green"->0x55ff55; case "aqua"->0x55ffff;
                case "red"->0xff5555; case "light_purple"->0xff55ff; case "yellow"->0xffff55;
                case "white"->0xffffff;
                default->throw new IllegalArgumentException("color");
            };
        }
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
        return decorate(original,scenes,translations,runs->{},reason->{});
    }

    static NbtMap decorate(NbtMap original, Set<String> scenes, Function<String,String> translations,
                           java.util.function.Consumer<List<Run>> learn) {
        return decorate(original,scenes,translations,learn,reason->{});
    }

    static NbtMap decorate(NbtMap original, Set<String> scenes, Function<String,String> translations,
                           java.util.function.Consumer<List<Run>> learn, java.util.function.Consumer<String> diagnostic) {
        if(!original.getList("inputs",NbtType.COMPOUND).isEmpty())return NormalDialog.decorate(original);
        Object raw=original.get("body");
        List<?> bodies=raw instanceof NbtMap map?List.of(map):raw instanceof List<?> list?list:List.of();
        if(bodies.size()>16)return NormalDialog.decorate(original);
        NbtMap body=null;
        Artwork artwork=null;
        for(Object part:bodies){
            if(!(part instanceof NbtMap map)||!Set.of("plain_message","minecraft:plain_message").contains(map.getString("type")))
                return NormalDialog.decorate(original);
            if(explicitEmpty(map.get("contents")))continue; // Java packs add a zero-width spacer body.
            if(body!=null)return NormalDialog.decorate(original); // multiple nonempty bodies need a new layout transport
            body=map;
            var collector=new Collector(translations,true);
            try{
                collector.visit(map.get("contents"),"minecraft:default",0xffffff,0);
                artwork=new Artwork(List.copyOf(collector.runs),List.copyOf(collector.actions.values()));
            }catch(IllegalArgumentException rejected){
                diagnostic.accept("component rejected: "+rejected.getMessage());
            }
        }
        if(body==null||artwork==null||artwork.runs().isEmpty())return NormalDialog.decorate(original);
        String key=key(artwork.runs());
        if(!scenes.contains(key)){
            if(artwork.runs().stream().anyMatch(r->!r.font().equals("minecraft:default")))
                diagnostic.accept("scene missing "+key.substring(0,12)+"; catalog="+scenes.size());
            if(artwork.runs().stream().anyMatch(r->!r.font().equals("minecraft:default"))
                    && (artwork.actions().isEmpty() || (Set.of("multi_action","minecraft:multi_action")
                    .contains(original.getString("type")) && "none".equals(original.getString("after_action")))))
                learn.accept(artwork.runs());
            return NormalDialog.decorate(original);
        }
        var replacement=body.toBuilder().putString("contents",PREFIX+key+"]").build();
        var copy=original.toBuilder();
        // A graphical composition can expose existing Java click commands as additional
        // native action buttons, but only for non-closing multi-action dialogs.
        if(!artwork.actions().isEmpty()){
            if(!Set.of("multi_action","minecraft:multi_action").contains(original.getString("type"))
                    || !"none".equals(original.getString("after_action")))
                return NormalDialog.decorate(original);
            var buttons=new ArrayList<>(original.getList("actions",NbtType.COMPOUND));
            if(buttons.size()+artwork.actions().size()>64)return NormalDialog.decorate(original);
            buttons.addAll(artwork.actions());
            copy.putList("actions",NbtType.COMPOUND,buttons);
        }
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

    private static boolean explicitEmpty(Object component){
        if(component instanceof String text)return text.isEmpty();
        if(component instanceof List<?> list)return list.stream().allMatch(GraphicalBody::explicitEmpty);
        if(component instanceof NbtMap map){
            if(map.size()==1 && map.containsKey(""))return explicitEmpty(map.get(""));
            return map.size()==1 && map.get("text") instanceof String text && text.isEmpty();
        }
        return false;
    }

    public static String artMarker(String value){
        return DialogLayout.PREFIX+"art_"+value.substring(DialogLayout.PREFIX.length());
    }
}
