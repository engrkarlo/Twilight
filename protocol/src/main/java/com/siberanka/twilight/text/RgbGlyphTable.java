/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.text;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Runtime lookup for Twilight's bounded pre-coloured RGB glyph bank. */
public final class RgbGlyphTable {
    public static final String PATH="twilight/rgb-glyphs.json";
    private static final char[] CODES="0123456789abcdefghijmnpqstuv".toCharArray();
    private static final int[] TINTS={0x000000,0x0000aa,0x00aa00,0x00aaaa,0xaa0000,0xaa00aa,0xffaa00,0xaaaaaa,
            0x555555,0x5555ff,0x55ff55,0x55ffff,0xff5555,0xff55ff,0xffff55,0xffffff,0xddd605,0xe3d4d1,
            0xcecaca,0x443a3b,0x971607,0xb4684d,0xdeb12d,0x11a036,0x2cbaa8,0x21497b,0x9a5cc6,0xeb7214};
    private static final double[][] TINT_LAB = new double[TINTS.length][];
    static { for (int i=0;i<TINTS.length;i++) TINT_LAB[i]=lab(TINTS[i]); }
    private final int[] bases;
    private final Map<Integer,int[]> glyphs;
    private final double[][] candidateLab;
    private final Map<Integer,Match> cache=new ConcurrentHashMap<>();
    private record Match(int base,char tint) {}
    private RgbGlyphTable(int[] bases,Map<Integer,int[]> glyphs){
        this.bases=bases.clone(); this.glyphs=Map.copyOf(glyphs);
        this.candidateLab=new double[bases.length*TINTS.length][];
        for(int base=0;base<bases.length;base++) for(int tint=0;tint<TINTS.length;tint++)
            candidateLab[base*TINTS.length+tint]=lab(multiply(bases[base],TINTS[tint]));
    }

    public static RgbGlyphTable parse(String json) {
        JsonObject root=JsonParser.parseString(json).getAsJsonObject();
        if(root.get("version").getAsInt()!=1) throw new IllegalArgumentException("Unsupported RGB glyph table");
        int[] bases=root.getAsJsonArray("base_colors").asList().stream().mapToInt(e->e.getAsInt()).toArray();
        if(bases.length==0||bases.length>128) throw new IllegalArgumentException("Invalid RGB palette");
        Map<Integer,int[]> glyphs=new HashMap<>();
        for(var e:root.getAsJsonObject("glyphs").entrySet()) {
            int cp=Integer.parseInt(e.getKey());
            int[] variants=e.getValue().getAsJsonArray().asList().stream().mapToInt(v->v.getAsInt()).toArray();
            if(variants.length!=bases.length) throw new IllegalArgumentException("Incomplete glyph variants for "+cp);
            glyphs.put(cp,variants);
        }
        return new RgbGlyphTable(bases,glyphs);
    }

    /** Rewrites §x§R§R§G§G§B§B and §#RRGGBB runs; all other formatting codes pass through. */
    public String rewriteLegacy(String input) {
        if(input==null||input.isEmpty()) return input;
        StringBuilder out=new StringBuilder(input.length()*2); Integer rgb=null;
        for(int i=0;i<input.length();) {
            char prefix=input.charAt(i);
            if((prefix=='\u00a7'||prefix=='&')&&i+13<input.length()&&input.charAt(i+1)=='x') {
                int color=parseHexSequence(input,i,prefix);
                if(color>=0){rgb=color;i+=14;continue;}
            }
            if((prefix=='\u00a7'||prefix=='&')&&i+7<input.length()&&input.charAt(i+1)=='#') {
                try{rgb=Integer.parseInt(input.substring(i+2,i+8),16);i+=8;continue;}catch(NumberFormatException ignored){}
            }
            char ch=input.charAt(i);
            if(ch=='\u00a7'&&i+1<input.length()) {
                char code=Character.toLowerCase(input.charAt(i+1)); out.append(ch).append(input.charAt(i+1));
                if(code=='r'||isTint(code)) rgb=null;
                i+=2; continue;
            }
            int cp=input.codePointAt(i),length=Character.charCount(cp); int[] variants=glyphs.get(cp);
            if(rgb!=null) {
                if (variants != null) {
                    if (cache.size() > 4096) cache.clear();
                    Match selected=cache.computeIfAbsent(rgb,this::match);
                    out.append('\u00a7').append(selected.tint()).appendCodePoint(variants[selected.base()]);
                } else {
                    out.append('\u00a7').append(nearestTint(rgb)).appendCodePoint(cp);
                }
            } else out.appendCodePoint(cp);
            i+=length;
        }
        return out.toString();
    }

    private Match match(int target) {
        double[] wanted=lab(target); double best=Double.POSITIVE_INFINITY; Match result=new Match(0,'f');
        for(int index=0;index<candidateLab.length;index++) {
            double[] candidate=candidateLab[index];
            double d=sq((wanted[0]-candidate[0])*1.25)+sq(wanted[1]-candidate[1])+sq(wanted[2]-candidate[2]);
            if(d<best){best=d;result=new Match(index/TINTS.length,CODES[index%TINTS.length]);}
        }
        return result;
    }
    private static char nearestTint(int target) {
        double[] wanted=lab(target); double best=Double.POSITIVE_INFINITY; char result='f';
        for(int i=0;i<TINTS.length;i++) {
            double[] candidate=TINT_LAB[i];
            double d=sq((wanted[0]-candidate[0])*1.25)+sq(wanted[1]-candidate[1])+sq(wanted[2]-candidate[2]);
            if(d<best){best=d;result=CODES[i];}
        }
        return result;
    }
    private static int parseHexSequence(String s,int at,char prefix) {
        try{StringBuilder h=new StringBuilder(6);for(int n=0;n<6;n++){int p=at+2+n*2;if(s.charAt(p)!=prefix)return -1;h.append(s.charAt(p+1));}return Integer.parseInt(h.toString(),16);}
        catch(RuntimeException e){return -1;}
    }
    private static boolean isTint(char c){for(char code:CODES)if(code==c)return true;return false;}
    private static int multiply(int a,int b){int r=((a>>>16&255)*(b>>>16&255)+127)/255,g=((a>>>8&255)*(b>>>8&255)+127)/255,bl=((a&255)*(b&255)+127)/255;return r<<16|g<<8|bl;}
    private static double[] lab(int rgb){
        double r=linear((rgb>>>16&255)/255d),g=linear((rgb>>>8&255)/255d),b=linear((rgb&255)/255d);
        double x=pivot((r*.4124+g*.3576+b*.1805)/.95047),y=pivot(r*.2126+g*.7152+b*.0722),z=pivot((r*.0193+g*.1192+b*.9505)/1.08883);
        return new double[]{116*y-16,500*(x-y),200*(y-z)};
    }
    private static double linear(double c){return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    private static double pivot(double c){return c>.008856?Math.cbrt(c):7.787*c+16d/116;}
    private static double sq(double v){return v*v;}
}