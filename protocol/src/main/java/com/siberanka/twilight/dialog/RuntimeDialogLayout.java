/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import org.cloudburstmc.nbt.NbtMap;
import java.util.*;
import java.util.function.Function;

/** Immutable layout of actual incoming bodies, with original action definitions
 * left intact. No synthetic clicks, state mutation or client transport here. */
public final class RuntimeDialogLayout {
    private RuntimeDialogLayout(){}
    /** One conservative visual glyph bound, not yet a client hit-test guarantee. */
    public record HitRegion(int x,int y,int width,int height,int layer,NbtMap button){}
    public record Body(int index,int declaredWidth,RuntimeGlyphLayout.Layout layout,List<HitRegion> hitRegions){
        public Body{hitRegions=List.copyOf(hitRegions);}
        public Body(int index,int declaredWidth,RuntimeGlyphLayout.Layout layout){this(index,declaredWidth,layout,List.of());}
    }
    public record Page(NbtMap original,List<Body> bodies,List<NbtMap> artworkActions){
        public Page{bodies=List.copyOf(bodies);artworkActions=List.copyOf(artworkActions);}
        public int drawCount(){return bodies.stream().mapToInt(b->b.layout().draws().size()).sum();}
    }
    public enum Status { READY, NOT_GRAPHICAL, NO_CATALOG, UNSUPPORTED_BODY, UNSUPPORTED_COMPONENT, MISSING_GLYPH, BUDGET }
    public record Result(Status status,Page page,String detail){
        public Result(Status status,Page page){this(status,page,"");}
    }
    private static Result fail(Status status){return new Result(status,null);}

    public static Result resolve(NbtMap original,DialogGlyphCatalog catalog,Function<String,String> translations){
        if(catalog==null)return fail(Status.NO_CATALOG);
        Object raw=original.get("body");
        if(raw!=null && !(raw instanceof NbtMap) && !(raw instanceof List<?>))return fail(Status.UNSUPPORTED_BODY);
        List<?> parts=raw instanceof NbtMap map?List.of(map):raw instanceof List<?> list?list:List.of();
        if(parts.size()>16)return fail(Status.BUDGET);
        // Resolve each actual body independently. Empty spacer bodies remain represented
        // in the original packet; nonempty native text is not silently dropped.
        var bodies=new ArrayList<Body>();
        var actions=new LinkedHashSet<NbtMap>();
        boolean graphical=false;int chars=0,draws=0;
        for(int i=0;i<parts.size();i++){
            if(!(parts.get(i) instanceof NbtMap body)||
                    !Set.of("plain_message","minecraft:plain_message").contains(body.getString("type")))
                return fail(Status.UNSUPPORTED_BODY);
            var artwork=GraphicalBody.resolveArtwork(body.get("contents"),translations);
            if(artwork==null)return fail(Status.UNSUPPORTED_COMPONENT);
            if(artwork.runs().isEmpty())continue;
            actions.addAll(artwork.actions());
            if(actions.size()>64)return fail(Status.BUDGET);
            graphical|=artwork.runs().stream().anyMatch(r->!r.font().equals("minecraft:default"));
            chars+=artwork.runs().stream().mapToInt(r->r.text().length()).sum();
            if(chars>2048)return fail(Status.BUDGET);
            var result=RuntimeGlyphLayout.layout(artwork.runs(),catalog);
            if(!result.supported())return new Result(switch(result.failure()){
                case MISSING_GLYPH->Status.MISSING_GLYPH;case BUDGET->Status.BUDGET;
                default->Status.UNSUPPORTED_COMPONENT;},null,result.detail());
            var layout=result.layout();
            if((draws+=layout.draws().size())>512)return fail(Status.BUDGET);
            int width=body.getInt("width",200);
            if(width<1||width>1024)return fail(Status.UNSUPPORTED_BODY);
            var regions=new ArrayList<HitRegion>();
            int span=0,layer=0;
            for(var draw:layout.draws()){
                while(span<artwork.hitSpans().size() && artwork.hitSpans().get(span).to()<=draw.sourceIndex())span++;
                if(span<artwork.hitSpans().size()){
                    var hit=artwork.hitSpans().get(span);
                    if(hit.from()<=draw.sourceIndex() && draw.sourceIndex()<hit.to())
                        regions.add(new HitRegion(draw.x(),draw.y(),draw.width(),draw.height(),layer,hit.button()));
                }
                layer++;
            }
            bodies.add(new Body(i,width,layout,regions));
        }
        if(!graphical||bodies.isEmpty())return fail(Status.NOT_GRAPHICAL);
        return new Result(Status.READY,new Page(original,bodies,List.copyOf(actions)));
    }
}
