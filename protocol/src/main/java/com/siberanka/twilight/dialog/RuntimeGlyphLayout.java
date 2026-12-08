/* Copyright (c) 2026 siberanka. Twilight License, see LICENSE. */
package com.siberanka.twilight.dialog;

import java.util.*;

/** Transport-neutral Java logical coordinates. The renderer consumes ordered
 * individual textures; no page image, player cache or network operation is needed. */
public final class RuntimeGlyphLayout {
    private RuntimeGlyphLayout(){}
    public record Draw(String texture,int codepoint,int x,int y,int width,int height,int rgb,int sourceIndex){
        public Draw(String texture,int codepoint,int x,int y,int width,int height,int rgb){
            this(texture,codepoint,x,y,width,height,rgb,-1);
        }
    }
    public record Layout(List<Draw> draws,int minX,int minY,int width,int height,List<Float> lineAdvances){
        public Layout{draws=List.copyOf(draws);lineAdvances=List.copyOf(lineAdvances);}
    }
    public enum Failure { MISSING_GLYPH, BUDGET, EMPTY, INVALID }
    public record Result(Layout layout,Failure failure,String detail){
        public Result(Layout layout,Failure failure){this(layout,failure,"");}
        public boolean supported(){return layout!=null;}
    }
    private static Result fail(Failure failure){return new Result(null,failure);}

    public static Result layout(List<GraphicalBody.Run> runs,DialogGlyphCatalog catalog){
        return layout(runs,catalog,1024,512);
    }
    /** Legacy static fallback uses its original 512-unit/128-draw limits. */
    public static Result layout(List<GraphicalBody.Run> runs,DialogGlyphCatalog catalog,int maxDim,int maxDraws){
        if(catalog==null||runs==null||maxDim<1||maxDim>1024||maxDraws<1||maxDraws>512)return fail(Failure.INVALID);
        if(runs.size()>256)return fail(Failure.BUDGET);
        List<Float> widths=new ArrayList<>();float lineWidth=0;
        int chars=0;
        for(var run:runs){
            if(run==null||run.font()==null||run.text()==null||run.rgb()<0||run.rgb()>0xffffff)return fail(Failure.INVALID);
            if((chars+=run.text().length())>2048)return fail(Failure.BUDGET);
            for(int cp:run.text().codePoints().toArray()){
                if(cp=='\n'){widths.add(lineWidth);lineWidth=0;if(widths.size()*9>maxDim)return fail(Failure.BUDGET);continue;}
                var glyph=catalog.glyph(run.font(),cp);
                if(glyph==null){
                    String font=run.font().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")?run.font():"invalid-font";
                    return new Result(null,Failure.MISSING_GLYPH,font+" U+"+Integer.toHexString(cp).toUpperCase(Locale.ROOT));
                }
                lineWidth+=glyph.advance();
                if(!Float.isFinite(lineWidth)||Math.abs(lineWidth)>maxDim*2)return fail(Failure.BUDGET);
            }
        }
        widths.add(lineWidth);
        int line=0,baseline=0,minX=0,minY=0,maxX=0,maxY=0;
        float pen=-(int)Math.floor(widths.getFirst()/2);
        var draws=new ArrayList<Draw>();
        int sourceIndex=0;
        for(var run:runs)for(int cp:run.text().codePoints().toArray()){
            int index=sourceIndex++;
            if(cp=='\n'){
                pen=-(int)Math.floor(widths.get(++line)/2);baseline+=9;continue;
            }
            var glyph=catalog.glyph(run.font(),cp);
            if(glyph.texture()!=null){
                if(draws.size()>=maxDraws)return fail(Failure.BUDGET);
                int x=Math.round(pen),y=baseline-glyph.ascent();
                draws.add(new Draw(glyph.texture(),cp,x,y,glyph.width(),glyph.height(),run.rgb(),index));
                minX=Math.min(minX,x);minY=Math.min(minY,y);
                maxX=Math.max(maxX,x+glyph.width());maxY=Math.max(maxY,y+glyph.height());
                if(maxX-minX>maxDim||maxY-minY>maxDim)return fail(Failure.BUDGET);
            }
            pen+=glyph.advance();
            if(!Float.isFinite(pen)||Math.abs(pen)>maxDim*2)return fail(Failure.BUDGET);
        }
        if(draws.isEmpty()||maxX<=minX||maxY<=minY)return fail(Failure.EMPTY);
        return new Result(new Layout(draws,minX,minY,maxX-minX,maxY-minY,widths),null);
    }
}
