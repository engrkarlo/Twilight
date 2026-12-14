/*
 * Copyright (c) 2026 siberanka.
 * Licensed under the Twilight License (PolyForm Noncommercial 1.0.0 with additional terms); see LICENSE.
 */
package com.siberanka.twilight.text;

import java.util.ArrayList;
import java.util.List;

/**
 * RGB gradient primitives for text renderers. Interpolation is performed in linear-light sRGB;
 * palette fallback uses CIE Lab distance rather than raw RGB distance.
 *
 * <p>This class deliberately does not rewrite packet components or allocate resource-pack glyphs.
 * Callers can use the sampled colours with a renderer that owns a glyph atlas or another RGB-capable
 * output surface.
 */
public final class RgbGradient {
    private RgbGradient() {}

    public record Color(int red, int green, int blue) {
        public Color {
            if ((red | green | blue) < 0 || red > 255 || green > 255 || blue > 255) {
                throw new IllegalArgumentException("RGB channels must be between 0 and 255");
            }
        }
        public int packed() { return red << 16 | green << 8 | blue; }
        public static Color fromPacked(int rgb) {
            if ((rgb & 0xff000000) != 0) throw new IllegalArgumentException("not an RGB colour");
            return new Color(rgb >>> 16, rgb >>> 8 & 255, rgb & 255);
        }
    }

    /** A text code point and its sampled RGB colour. */
    public record Sample(int codePoint, Color color) {}

    /** Samples one or more stops evenly across Unicode code points, not UTF-16 code units. */
    public static List<Sample> sample(String text, List<Color> stops) {
        if (text == null || stops == null || stops.isEmpty()) throw new IllegalArgumentException("text and stops are required");
        int[] points = text.codePoints().toArray();
        if (points.length == 0) return List.of();
        if (stops.size() == 1 || points.length == 1) {
            Color color = stops.get(0);
            return java.util.Arrays.stream(points).mapToObj(cp -> new Sample(cp, color)).toList();
        }
        List<Sample> result = new ArrayList<>(points.length);
        for (int i = 0; i < points.length; i++) {
            double position = (double) i / (points.length - 1) * (stops.size() - 1);
            int segment = Math.min(stops.size() - 2, (int) position);
            double local = position - segment;
            Color a = stops.get(segment), b = stops.get(segment + 1);
            result.add(new Sample(points[i], new Color(
                    channel(a.red(), b.red(), local),
                    channel(a.green(), b.green(), local),
                    channel(a.blue(), b.blue(), local))));
        }
        return List.copyOf(result);
    }

    /** Parses #RGB, #RRGGBB, or RRGGBB. */
    public static Color parse(String value) {
        if (value == null) throw new IllegalArgumentException("colour is required");
        String hex = value.startsWith("#") ? value.substring(1) : value;
        if (hex.length() == 3) {
            return new Color(Integer.parseInt(hex.substring(0, 1).repeat(2), 16),
                    Integer.parseInt(hex.substring(1, 2).repeat(2), 16),
                    Integer.parseInt(hex.substring(2, 3).repeat(2), 16));
        }
        if (hex.length() != 6) throw new IllegalArgumentException("expected #RGB or #RRGGBB: " + value);
        return Color.fromPacked(Integer.parseInt(hex, 16));
    }

    /** Returns the closest of the 28 Bedrock legacy colours using CIE76 Lab distance. */
    public static int nearestBedrockColor(Color color) {
        double[] target = lab(color);
        int best = 0;
        double distance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < BEDROCK.length; i++) {
            double[] candidate = lab(Color.fromPacked(BEDROCK[i]));
            double d = square(target[0] - candidate[0]) + square(target[1] - candidate[1]) + square(target[2] - candidate[2]);
            if (d < distance) { distance = d; best = i; }
        }
        return best;
    }

    /** Bedrock legacy palette in code order: 0-9, a-f, then the six extended colours. */
    private static final int[] BEDROCK = {
            0x000000,0x0000aa,0x00aa00,0x00aaaa,0xaa0000,0xaa00aa,0xffaa00,0xaaaaaa,
            0x555555,0x5555ff,0x55ff55,0x55ffff,0xff5555,0xff55ff,0xffff55,0xffffff,
            0xddd605,0xe3d4d1,0xcecaca,0x443a3b,0x971607,0xb4684d,0xdeb12d,0x11a036,
            0x2cbaa8,0x21497b,0x9a5cc6,0xeb7214
    };

    private static int channel(int a, int b, double t) {
        double x = toLinear(a / 255.0), y = toLinear(b / 255.0);
        double value = fromLinear(x + (y - x) * t);
        return (int) Math.round(Math.max(0, Math.min(1, value)) * 255);
    }
    private static double toLinear(double c) { return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4); }
    private static double fromLinear(double c) { return c <= .0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - .055; }
    private static double square(double x) { return x * x; }

    private static double[] lab(Color c) {
        double r = toLinear(c.red() / 255.0), g = toLinear(c.green() / 255.0), b = toLinear(c.blue() / 255.0);
        double x = (r * .4124 + g * .3576 + b * .1805) / .95047;
        double y = (r * .2126 + g * .7152 + b * .0722);
        double z = (r * .0193 + g * .1192 + b * .9505) / 1.08883;
        x = pivot(x); y = pivot(y); z = pivot(z);
        return new double[]{116 * y - 16, 500 * (x - y), 200 * (y - z)};
    }
    private static double pivot(double value) {
        return value > .008856 ? Math.cbrt(value) : 7.787 * value + 16.0 / 116;
    }
}
