package com.framecanvas.studio;

import java.util.ArrayList;
import java.util.List;

/** Reads every GIF image block and its original delay without decoding all pixels. */
public final class GifTimeline {
    public final int[] timesMs;
    public final int[] delaysMs;
    private GifTimeline(int[] timesMs, int[] delaysMs) { this.timesMs = timesMs; this.delaysMs = delaysMs; }

    public static GifTimeline parse(byte[] gif) {
        List<Integer> times = new ArrayList<>(), delays = new ArrayList<>();
        int p = 13, time = 0, pendingDelay = 100;
        if (gif.length < 13) return empty();
        int packed = u8(gif, 10);
        if ((packed & 0x80) != 0) p += 3 * (1 << ((packed & 7) + 1));
        while (p < gif.length) {
            int marker = u8(gif, p++);
            if (marker == 0x3B) break;
            if (marker == 0x21) {
                if (p >= gif.length) break;
                int label = u8(gif, p++);
                if (label == 0xF9 && p < gif.length) {
                    int size = u8(gif, p++);
                    if (size >= 4 && p + size <= gif.length) {
                        int hundredths = u8(gif, p + 1) | (u8(gif, p + 2) << 8);
                        pendingDelay = hundredths == 0 ? 100 : Math.max(10, hundredths * 10);
                    }
                    p += size; if (p < gif.length) p++;
                } else p = skipBlocks(gif, p);
            } else if (marker == 0x2C) {
                if (p + 9 > gif.length) break;
                int imagePacked = u8(gif, p + 8); p += 9;
                if ((imagePacked & 0x80) != 0) p += 3 * (1 << ((imagePacked & 7) + 1));
                if (p >= gif.length) break;
                p++; p = skipBlocks(gif, p);
                times.add(time); delays.add(pendingDelay); time += pendingDelay; pendingDelay = 100;
            } else break;
        }
        int[] t = new int[times.size()], d = new int[delays.size()];
        for (int i = 0; i < t.length; i++) { t[i] = times.get(i); d[i] = delays.get(i); }
        return new GifTimeline(t, d);
    }

    private static int skipBlocks(byte[] bytes, int p) {
        while (p < bytes.length) { int size = u8(bytes, p++); if (size == 0) break; p = Math.min(bytes.length, p + size); }
        return p;
    }
    private static int u8(byte[] value, int index) { return value[index] & 0xFF; }
    private static GifTimeline empty() { return new GifTimeline(new int[0], new int[0]); }
}
