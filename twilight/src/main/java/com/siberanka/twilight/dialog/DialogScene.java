/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import com.google.gson.*;
import com.siberanka.twilight.text.TextLayoutTable;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/** Layout of the resolved Java body, not a copy of datapack recipes or progression. */
public final class DialogScene {
    public static final int CANVAS = 280, MAX_CELLS = 192;
    public static final String TITLE = "twilight:dialog:v2";
    private static final Pattern FORMAT = Pattern.compile("%(?:(\\d+)\\$)?s|%%");
    public record Glyph(String texture, int width, int height, int ascent, float advance) {}
    public record Cell(int x,int y,int width,int height,String texture,String text,
                       JsonObject action,String tooltip,int originalButton) {
        public boolean clickable() {return action!=null || tooltip!=null || originalButton>=0;}
        public String wire() {
            char kind=texture!=null?(clickable()?'b':'i'):originalButton>=0?'a':clickable()?'c':'t';
            if(x<0||y<0||width<1||height<1||x+width>CANVAS||y+height>CANVAS)
                throw new IllegalArgumentException("dialog cell outside canvas");
            return String.format(Locale.ROOT,"tw%03d%03d%03d%03d%c|%s",x,y,width,height,kind,texture!=null?texture:text==null?"":text);
        }
    }
    public record Page(List<Cell> cells,boolean graphical) {}
    private record Style(String font,String color,JsonObject action,String tooltip) {}
    private record Run(String text,Style style,String texture) {
        Run(String text,Style style){this(text,style,null);}
    }
    private record Element(float x,int y,int width,int height,String texture,String text,Style style) {}
    private final Map<String,Map<Integer,Glyph>> fonts;
    private final TextLayoutTable metrics;
    private final Map<String,String> sprites;
    private final Function<String,String> translations;
    private final List<Element> elements=new ArrayList<>();
    private final List<Run> runs=new ArrayList<>();
    private int chars, visits;
    private float pen;
    private int y,lineStart;
    private boolean graphical;
    private String fallbackReason="not evaluated";
    public String fallbackReason(){return fallbackReason;}
    private Page fallback(String reason){fallbackReason=reason;return null;}

    public DialogScene(Map<String,Map<Integer,Glyph>> fonts,TextLayoutTable metrics,Function<String,String> translations) {
        this(fonts,metrics,translations,Map.of());
    }
    public DialogScene(Map<String,Map<Integer,Glyph>> fonts,TextLayoutTable metrics,Function<String,String> translations,Map<String,String> sprites){
        this.fonts=fonts;this.metrics=metrics;this.translations=translations;this.sprites=sprites;
    }
    public Page layout(JsonObject dialog) {
        if(!List.of("multi_action","minecraft:multi_action","notice","minecraft:notice").contains(str(dialog,"type","")))return fallback("unsupported dialog type");
        if(dialog.has("inputs") && (!dialog.get("inputs").isJsonArray()||!dialog.getAsJsonArray("inputs").isEmpty()))return fallback("inputs require native form");
        Style plain=new Style("minecraft:default","",null,null);
        JsonElement body=dialog.get("body");
        List<JsonElement> bodies=new ArrayList<>();
        if(body!=null){if(body.isJsonArray())body.getAsJsonArray().forEach(bodies::add);else bodies.add(body);}
        if(bodies.size()>32)return fallback("body count exceeds 32");
        for(JsonElement raw:bodies) {
            JsonObject b=obj(raw);
            if(!List.of("plain_message","minecraft:plain_message").contains(str(b,"type","")))return fallback("unsupported body type");
            int width=Math.clamp(integer(b,"width",200),1,320);
            runs.clear();expand(b.get("contents"),plain,0);
            for(Run run:runs)draw(run,width);
            finishLine(width);y+=12;
        }
        List<JsonObject> actions=new ArrayList<>();
        if(dialog.has("actions"))for(JsonElement a:dialog.getAsJsonArray("actions"))actions.add(obj(a));
        else if(dialog.has("action"))actions.add(obj(dialog.get("action")));
        if(dialog.has("exit_action"))actions.add(obj(dialog.get("exit_action")));
        int columns=Math.clamp(integer(dialog,"columns",1),1,16);
        boolean spriteActions=actions.stream().anyMatch(a->sprite(a.get("label"))!=null);
        if(!graphical&&(spriteActions||columns>1))return grid(dialog,actions,columns,spriteActions);
        if(!graphical||elements.isEmpty()||actions.size()>8)return fallback(!graphical?"no graphical body or eligible grid":elements.isEmpty()?"empty body":"graphical action limit exceeded");
        int minX=elements.stream().mapToInt(e->(int)Math.floor(e.x())).min().orElse(0);
        int maxX=elements.stream().mapToInt(e->(int)Math.ceil(e.x()+e.width())).max().orElse(0);
        int minY=elements.stream().mapToInt(Element::y).min().orElse(0);
        int maxY=elements.stream().mapToInt(e->e.y()+e.height()).max().orElse(0);
        int contentW=maxX-minX,contentH=maxY-minY;
        if(contentW>512||contentH>512||contentW<1||contentH<1)return fallback("content bounds outside limits");
        double scale=Math.min(1,Math.min(264.0/contentW,234.0/contentH));
        int dx=(CANVAS-(int)Math.ceil(contentW*scale))/2,dy=20;
        List<Cell> cells=new ArrayList<>();
        String title=plainText(dialog.get("title"),0);
        if(!title.isBlank())cells.add(new Cell(8,3,264,12,null,title,null,null,-1));
        for(Element e:elements)cells.add(new Cell(dx+(int)Math.round((e.x()-minX)*scale),
                dy+(int)Math.round((e.y()-minY)*scale),Math.max(1,(int)Math.round(e.width()*scale)),
                Math.max(1,(int)Math.round(e.height()*scale)),e.texture(),e.text(),e.style().action(),e.style().tooltip(),-1));
        int top=Math.min(CANVAS-20,20+(int)Math.ceil(contentH*scale)+5);
        int w=Math.min(120,260/Math.max(1,actions.size()));
        for(int i=0;i<actions.size();i++){
            String label=plainText(actions.get(i).get("label"),0);
            cells.add(new Cell((CANVAS-w*actions.size())/2+i*w,top,w-2,17,null,label,null,null,i));
        }
        if(cells.size()>MAX_CELLS)return fallback("cell budget exceeded");
        for(Cell c:cells)c.wire();
        return new Page(List.copyOf(cells),true);
    }
    /** Preserve Java button order, including exit, while fitting an icon grid on mobile. */
    private Page grid(JsonObject dialog,List<JsonObject> actions,int requestedColumns,boolean icons){
        int exit=dialog.has("exit_action")?1:0, total=actions.size()-exit;
        if(total<1||actions.size()>MAX_CELLS-8)return fallback("grid action count outside limits");
        int columns=icons?Math.min(12,Math.max(4,requestedColumns)):Math.min(3,requestedColumns);
        columns=Math.min(columns,total);
        int rows=(total+columns-1)/columns;
        int step=Math.min(icons?24:25,202/Math.max(1,rows));
        if(step<12)return fallback("grid rows exceed canvas");
        int w=264/columns;
        List<Cell> cells=new ArrayList<>();
        String title=plainText(dialog.get("title"),0);
        if(!title.isBlank())cells.add(new Cell(8,3,264,12,null,title,null,null,-1));
        int headerY=18;
        for(Element e:elements){
            if(e.texture()!=null||e.text()==null||headerY>41)continue;
            String text=e.text();
            if(text.length()>160)text=text.substring(0,157)+"...";
            cells.add(new Cell(8,headerY,264,9,null,text,null,null,-1));
            headerY+=10;
        }
        for(int i=0;i<total;i++){
            JsonObject a=actions.get(i);
            String icon=sprite(a.get("label"));
            String label=plainText(a.get("label"),0);
            if(label.isBlank())label=plainText(a.get("tooltip"),0);
            if(label.isBlank())label="Item "+(i+1);
            int x=8+(i%columns)*w,y=50+(i/columns)*step;
            cells.add(new Cell(x+1,y,w-2,step-2,icon,label,null,null,i));
        }
        if(exit==1){
            String label=plainText(actions.getLast().get("label"),0);
            cells.add(new Cell(80,258,120,18,null,label,null,null,total));
        }
        if(cells.size()>MAX_CELLS)return fallback("cell budget exceeded");
        for(Cell cell:cells)cell.wire();
        return new Page(List.copyOf(cells),true);
    }

    private String sprite(JsonElement value){
        if(value==null||value.isJsonNull())return null;
        if(value.isJsonArray()){
            for(JsonElement child:value.getAsJsonArray()){String path=sprite(child);if(path!=null)return path;}
            return null;
        }
        if(!value.isJsonObject())return null;
        JsonObject c=value.getAsJsonObject();
        String id=str(c,"sprite","");
        if(!id.isEmpty()){
            if(!id.contains(":"))id="minecraft:"+id;
            String result=sprites.get(id);
            if(result!=null)return result;
        }
        return sprite(c.get("extra"));
    }

    private void draw(Run run,int width) {
        Style style=run.style();
        if(run.texture()!=null){
            graphical=true;
            if(pen+16>width&&pen>0){finishLine(width);y+=9;}
            add(new Element(pen,y-7,16,16,run.texture(),null,style));pen+=17;return;
        }
        StringBuilder text=new StringBuilder();
        float start=pen;
        for(int cp:run.text().codePoints().toArray()) {
            if(cp=='\n') {
                flush(text,start,style);finishLine(width);y+=9;start=0;continue;
            }
            Glyph g=fonts.getOrDefault(style.font(),Map.of()).get(cp);
            if(g!=null){
                flush(text,start,style);
                if(g.texture()!=null){
                    graphical=true;
                    add(new Element(pen,y+7-g.ascent(),g.width(),g.height(),g.texture(),null,style));
                }
                pen+=g.advance();start=pen;
            } else {
                if(!style.font().equals("minecraft:default") && cp!=' ')
                    throw new IllegalArgumentException("unknown custom dialog glyph U+"+Integer.toHexString(cp)+" in "+style.font());
                float advance=metrics==null?Float.NaN:metrics.textAdvance(cp);
                if(!Float.isFinite(advance))advance=cp==' '?4:6;
                if(pen+advance>width && pen>0 && text.length()>0){
                    flush(text,start,style);finishLine(width);y+=9;start=0;
                }
                text.appendCodePoint(cp);pen+=advance;
            }
            if(!Float.isFinite(pen)||Math.abs(pen)>2048||y>512)throw new IllegalArgumentException("dialog layout exceeds bounds");
        }
        flush(text,start,style);
    }
    // Java's dialog message widget centers each line by its final advance,
    // not by the ink bounds of a huge background glyph. Negative spacing
    // makes these two values very different in graphical books.
    private void finishLine(int width) {
        float offset=(width-Math.round(pen))/2;
        for(int i=lineStart;i<elements.size();i++){
            Element e=elements.get(i);
            elements.set(i,new Element(e.x()+offset,e.y(),e.width(),e.height(),e.texture(),e.text(),e.style()));
        }
        lineStart=elements.size();pen=0;
    }
    private void flush(StringBuilder text,float start,Style style) {
        if(text.length()==0)return;
        if(!text.toString().isBlank())
            add(new Element(start,y,Math.max(1,Math.round(pen-start)),9,null,style.color()+text,style));
        text.setLength(0);
    }
    private void add(Element e){if(elements.size()>=MAX_CELLS)throw new IllegalArgumentException("too many dialog cells");elements.add(e);}
    private void expand(JsonElement value,Style inherited,int depth) {
        if(value==null||value.isJsonNull())return;
        if(depth>32||++visits>4096)throw new IllegalArgumentException("dialog component depth");
        if(value.isJsonPrimitive()){emit(value.getAsString(),inherited);return;}
        if(value.isJsonArray()){for(JsonElement e:value.getAsJsonArray())expand(e,inherited,depth+1);return;}
        JsonObject c=obj(value);
        if(c.size()==1&&c.has("")){expand(c.get(""),inherited,depth+1);return;}
        String font=str(c,"font",inherited.font());
        if(!font.contains(":"))font="minecraft:"+font;
        String color=c.has("color")?color(str(c,"color","")):inherited.color();
        JsonObject action=inherited.action();
        if(c.has("click_event")||c.has("clickEvent")){
            JsonObject raw=obj(c.get(c.has("click_event")?"click_event":"clickEvent"));
            String type=str(raw,"action","");
            if(type.startsWith("minecraft:"))type=type.substring(10);
            action=new JsonObject();action.addProperty("type",type);
            if(type.equals("run_command"))action.addProperty("command",str(raw,"command",str(raw,"value","")));
            else if(type.equals("open_url"))action.addProperty("url",str(raw,"url",str(raw,"value","")));
            else throw new IllegalArgumentException("unsupported body click action "+type);
        }
        String tooltip=inherited.tooltip();
        if(c.has("hover_event")||c.has("hoverEvent")){
            JsonObject h=obj(c.get(c.has("hover_event")?"hover_event":"hoverEvent"));
            if(str(h,"action","").endsWith("show_text"))tooltip=plainText(h.has("value")?h.get("value"):h.get("contents"),depth+1);
        }
        Style style=new Style(font,color,action,tooltip);
        if(c.has("sprite")){
            String texture=sprite(c);
            if(texture!=null)runs.add(new Run("",style,texture));
            else emit(str(c,"fallback",""),style);
        }else if(c.has("text"))emit(str(c,"text",""),style);
        else if(c.has("translate")){
            String key=str(c,"translate","");
            String template=translations.apply(key);
            if(template==null||template.equals(key)&&c.has("fallback"))template=str(c,"fallback",key);
            JsonArray args=c.has("with")&&c.get("with").isJsonArray()?c.getAsJsonArray("with"):new JsonArray();
            var matcher=FORMAT.matcher(template);int last=0,next=0;
            while(matcher.find()){
                emit(template.substring(last,matcher.start()),style);
                if(matcher.group().equals("%%"))emit("%",style);
                else {int i=matcher.group(1)==null?next++:Integer.parseInt(matcher.group(1))-1;
                    if(i<0||i>=args.size())throw new IllegalArgumentException("missing translation argument");
                    expand(args.get(i),style,depth+1);}
                last=matcher.end();
            }
            emit(template.substring(last),style);
        } else if(c.has("score")||c.has("selector")||c.has("nbt")||c.has("keybind"))
            throw new IllegalArgumentException("unresolved dialog component");
        if(c.has("extra"))expand(c.get("extra"),style,depth+1);
    }
    private void emit(String s,Style style){
        chars+=s.length();if(chars>16384)throw new IllegalArgumentException("dialog text exceeds budget");
        if(!s.isEmpty())runs.add(new Run(s,style));
    }
    private String plainText(JsonElement value,int depth) {
        if(value==null||value.isJsonNull()||depth>24)return "";
        if(value.isJsonPrimitive())return value.getAsString();
        if(value.isJsonArray()){StringBuilder b=new StringBuilder();for(JsonElement e:value.getAsJsonArray()){
            b.append(plainText(e,depth+1));if(b.length()>1024)throw new IllegalArgumentException("tooltip too long");}return b.toString();}
        JsonObject c=obj(value);
        if(c.size()==1&&c.has(""))return plainText(c.get(""),depth+1);
        String s=str(c,"text","");
        if(c.has("translate")){String k=str(c,"translate","");s=Objects.requireNonNullElse(translations.apply(k),str(c,"fallback",k));if(s.equals(k)&&c.has("fallback"))s=str(c,"fallback",k);
            if(c.has("with")&&c.get("with").isJsonArray()){
                JsonArray a=c.getAsJsonArray("with");var m=FORMAT.matcher(s);StringBuffer b=new StringBuffer();int n=0;
                while(m.find()){int i=m.group(1)==null?n++:Integer.parseInt(m.group(1))-1;
                    String replacement=m.group().equals("%%")?"%":i>=0&&i<a.size()?plainText(a.get(i),depth+1):"";
                    m.appendReplacement(b,java.util.regex.Matcher.quoteReplacement(replacement));}
                m.appendTail(b);s=b.toString();}}
        // Tooltip details are native text, not a second glyph canvas.
        String font=str(c,"font","");
        if(!font.isEmpty()&&!font.equals("minecraft:default")){
            Map<Integer,Glyph> glyphs=fonts.getOrDefault(font,Map.of());
            StringBuilder clean=new StringBuilder();
            s.codePoints().filter(cp->!glyphs.containsKey(cp)||cp==' ').forEach(clean::appendCodePoint);
            s=clean.toString();
        }
        if(c.has("extra"))s+=plainText(c.get("extra"),depth+1);
        if(s.length()>1024)throw new IllegalArgumentException("dialog label too long");
        return s;
    }
    private static String color(String value){
        // Native label colors are approximate. Bitmap artwork itself is kept untouched.
        String names="black,dark_blue,dark_green,dark_aqua,dark_red,dark_purple,gold,gray,dark_gray,blue,green,aqua,red,light_purple,yellow,white";
        String[] a=names.split(",");for(int i=0;i<a.length;i++)if(a[i].equals(value))return "§"+"0123456789abcdef".charAt(i);
        if(value.matches("#[0-9a-fA-F]{6}")){
            int rgb=Integer.parseInt(value.substring(1),16),best=0,distance=Integer.MAX_VALUE;
            int[] palette={0,0x0000aa,0x00aa00,0x00aaaa,0xaa0000,0xaa00aa,0xffaa00,0xaaaaaa,0x555555,0x5555ff,0x55ff55,0x55ffff,0xff5555,0xff55ff,0xffff55,0xffffff};
            for(int i=0;i<palette.length;i++){int r=(rgb>>16&255)-(palette[i]>>16&255),g=(rgb>>8&255)-(palette[i]>>8&255),b=(rgb&255)-(palette[i]&255);int d=r*r+g*g+b*b;if(d<distance){distance=d;best=i;}}
            return "§"+"0123456789abcdef".charAt(best);
        }
        return "";
    }
    private static JsonObject obj(JsonElement e){if(e==null||!e.isJsonObject())throw new IllegalArgumentException("expected dialog compound");return e.getAsJsonObject();}
    private static String str(JsonObject o,String key,String fallback){JsonElement e=o.get(key);return e!=null&&e.isJsonPrimitive()?e.getAsString():fallback;}
    private static int integer(JsonObject o,String key,int fallback){return o.has(key)?o.get(key).getAsInt():fallback;}
}
