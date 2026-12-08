package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dependency-free GIF89a encoder with an adaptive palette for every frame.
 */
public final class GifEncoder implements AutoCloseable {
    private final OutputStream out;
    private final int width;
    private final int height;
    private final int delayCs;
    private int[] previousPixels;
    private boolean closed;

    public GifEncoder(OutputStream out, int width, int height, int fps) throws IOException {
        this.out = out;
        this.width = width;
        this.height = height;
        this.delayCs = Math.max(2, Math.round(100f / Math.max(1, fps)));
        writeHeader();
    }

    public void writeFrame(Bitmap bitmap) throws IOException {
        writeFrame(bitmap, delayCs * 10);
    }

    public void writeFrame(Bitmap bitmap, int delayMs) throws IOException {
        if (closed) throw new IOException("Encoder is closed");
        if (bitmap.getWidth() != width || bitmap.getHeight() != height) {
            throw new IllegalArgumentException("All GIF frames must have the same size");
        }

        int[] pixels=new int[width*height];bitmap.getPixels(pixels,0,width,0,0,width,height);
        int left=0,top=0,right=width,bottom=height;
        if(previousPixels!=null){left=width;top=height;right=bottom=0;for(int y=0;y<height;y++)for(int x=0;x<width;x++){int at=y*width+x;if((pixels[at]&0x00ffffff)!=(previousPixels[at]&0x00ffffff)){if(x<left)left=x;if(x>=right)right=x+1;if(y<top)top=y;if(y>=bottom)bottom=y+1;}}if(right<=left||bottom<=top){left=top=0;right=bottom=1;}}
        int frameWidth=right-left,frameHeight=bottom-top;int[] region;
        if(left==0&&top==0&&frameWidth==width&&frameHeight==height)region=pixels;else{region=new int[frameWidth*frameHeight];for(int y=0;y<frameHeight;y++)System.arraycopy(pixels,(top+y)*width+left,region,y*frameWidth,frameWidth);}
        Palette frame = quantize(region);
        writeGraphicControlExtension(Math.max(2, Math.round(delayMs / 10f)));
        writeImageDescriptor(left,top,frameWidth,frameHeight);
        out.write(frame.colors);
        byte[] compressed = lzwCompress(frame.indexes);
        out.write(8); // LZW minimum code size
        int offset = 0;
        while (offset < compressed.length) {
            int length = Math.min(255, compressed.length - offset);
            out.write(length);
            out.write(compressed, offset, length);
            offset += length;
        }
        out.write(0);
        previousPixels=pixels;
    }

    private void writeHeader() throws IOException {
        out.write("GIF89a".getBytes(StandardCharsets.US_ASCII));
        writeShort(width);
        writeShort(height);
        out.write(0xF7); // global color table, 8-bit color resolution, 256 colors
        out.write(0); // background index
        out.write(0); // pixel aspect ratio
        for (int i = 0; i < 256; i++) {
            int r = ((i >> 5) & 0x07) * 255 / 7;
            int g = ((i >> 2) & 0x07) * 255 / 7;
            int b = (i & 0x03) * 255 / 3;
            out.write(r);
            out.write(g);
            out.write(b);
        }
        out.write(0x21);
        out.write(0xFF);
        out.write(11);
        out.write("NETSCAPE2.0".getBytes(StandardCharsets.US_ASCII));
        out.write(3);
        out.write(1);
        writeShort(0); // infinite loop
        out.write(0);
    }

    private void writeGraphicControlExtension(int frameDelayCs) throws IOException {
        out.write(0x21);
        out.write(0xF9);
        out.write(4);
        out.write(0x04); // restore to background disabled; keep previous frame
        writeShort(frameDelayCs);
        out.write(0);
        out.write(0);
    }

    private void writeImageDescriptor(int left,int top,int frameWidth,int frameHeight) throws IOException {
        out.write(0x2C);
        writeShort(left);
        writeShort(top);
        writeShort(frameWidth);
        writeShort(frameHeight);
        out.write(0x87); // adaptive 256-color local table, no interlace
    }

    private Palette quantize(int[] pixels) {
        int[] histogram = new int[32768];
        for (int color : pixels) histogram[bin(color)]++;
        int uniqueCount = 0;
        for (int count : histogram) if (count != 0) uniqueCount++;
        int[] unique = new int[uniqueCount];
        for (int i = 0, p = 0; i < histogram.length; i++) if (histogram[i] != 0) unique[p++] = i;

        List<ColorBox> boxes = new ArrayList<>();
        boxes.add(new ColorBox(unique, 0, unique.length, histogram));
        while (boxes.size() < 256) {
            int best = -1;
            long score = -1;
            for (int i = 0; i < boxes.size(); i++) {
                ColorBox box = boxes.get(i);
                if (box.end - box.start < 2) continue;
                long value = (long) box.count * Math.max(box.rangeR, Math.max(box.rangeG, box.rangeB));
                if (value > score) { score = value; best = i; }
            }
            if (best < 0) break;
            ColorBox box = boxes.remove(best);
            int channel = box.rangeR >= box.rangeG && box.rangeR >= box.rangeB ? 0 : box.rangeG >= box.rangeB ? 1 : 2;
            sortBins(unique, box.start, box.end - 1, channel);
            int half = box.count / 2, sum = 0, split = box.start + 1;
            for (int i = box.start; i < box.end - 1; i++) {
                sum += histogram[unique[i]];
                if (sum >= half) { split = i + 1; break; }
            }
            boxes.add(new ColorBox(unique, box.start, split, histogram));
            boxes.add(new ColorBox(unique, split, box.end, histogram));
        }

        byte[] colors = new byte[768];
        int paletteSize = boxes.size();
        int[] red = new int[paletteSize], green = new int[paletteSize], blue = new int[paletteSize];
        for (int i = 0; i < paletteSize; i++) {
            ColorBox box = boxes.get(i);
            long r = 0, g = 0, b = 0, total = 0;
            for (int p = box.start; p < box.end; p++) {
                int key = unique[p], weight = histogram[key];
                r += (long) (((key >> 10) & 31) * 255 / 31) * weight;
                g += (long) (((key >> 5) & 31) * 255 / 31) * weight;
                b += (long) ((key & 31) * 255 / 31) * weight;
                total += weight;
            }
            red[i] = (int) (r / Math.max(1, total));
            green[i] = (int) (g / Math.max(1, total));
            blue[i] = (int) (b / Math.max(1, total));
            colors[i * 3] = (byte) red[i]; colors[i * 3 + 1] = (byte) green[i]; colors[i * 3 + 2] = (byte) blue[i];
        }
        for (int i = paletteSize; i < 256; i++) {
            colors[i * 3] = colors[(paletteSize - 1) * 3];
            colors[i * 3 + 1] = colors[(paletteSize - 1) * 3 + 1];
            colors[i * 3 + 2] = colors[(paletteSize - 1) * 3 + 2];
        }

        int[] cache = new int[32768];
        Arrays.fill(cache, -1);
        byte[] indexes = new byte[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int key = bin(pixels[i]);
            int index = cache[key];
            if (index < 0) {
                int pr = Color.red(pixels[i]), pg = Color.green(pixels[i]), pb = Color.blue(pixels[i]);
                int best = 0, distance = Integer.MAX_VALUE;
                for (int p = 0; p < paletteSize; p++) {
                    int dr = pr - red[p], dg = pg - green[p], db = pb - blue[p];
                    int candidate = dr * dr + dg * dg + db * db;
                    if (candidate < distance) { distance = candidate; best = p; }
                }
                cache[key] = index = best;
            }
            indexes[i] = (byte) index;
        }
        return new Palette(colors, indexes);
    }

    private static int bin(int color) {
        return ((Color.red(color) >> 3) << 10) | ((Color.green(color) >> 3) << 5) | (Color.blue(color) >> 3);
    }

    private static void sortBins(int[] values, int low, int high, int channel) {
        int i = low, j = high;
        int pivot = component(values[(low + high) >>> 1], channel);
        while (i <= j) {
            while (component(values[i], channel) < pivot) i++;
            while (component(values[j], channel) > pivot) j--;
            if (i <= j) { int value = values[i]; values[i++] = values[j]; values[j--] = value; }
        }
        if (low < j) sortBins(values, low, j, channel);
        if (i < high) sortBins(values, i, high, channel);
    }

    private static int component(int bin, int channel) {
        return channel == 0 ? (bin >> 10) & 31 : channel == 1 ? (bin >> 5) & 31 : bin & 31;
    }

    private static final class ColorBox {
        final int start, end, count, rangeR, rangeG, rangeB;
        ColorBox(int[] values, int start, int end, int[] histogram) {
            this.start = start; this.end = end;
            int minR = 31, minG = 31, minB = 31, maxR = 0, maxG = 0, maxB = 0, total = 0;
            for (int i = start; i < end; i++) {
                int value = values[i], r = (value >> 10) & 31, g = (value >> 5) & 31, b = value & 31;
                minR = Math.min(minR, r); maxR = Math.max(maxR, r);
                minG = Math.min(minG, g); maxG = Math.max(maxG, g);
                minB = Math.min(minB, b); maxB = Math.max(maxB, b);
                total += histogram[value];
            }
            count = total; rangeR = maxR - minR; rangeG = maxG - minG; rangeB = maxB - minB;
        }
    }

    private static final class Palette {
        final byte[] colors, indexes;
        Palette(byte[] colors, byte[] indexes) { this.colors = colors; this.indexes = indexes; }
    }

    private static byte[] lzwCompress(byte[] data) throws IOException {
        final int clearCode = 256;
        final int endCode = 257;
        BitWriter bits = new BitWriter();
        Map<Integer, Integer> dictionary = new HashMap<>(4096);
        int codeSize = 9;
        int nextCode = 258;
        bits.write(clearCode, codeSize);

        if (data.length == 0) {
            bits.write(endCode, codeSize);
            return bits.finish();
        }

        int prefix = data[0] & 0xFF;
        for (int i = 1; i < data.length; i++) {
            int value = data[i] & 0xFF;
            int key = (prefix << 8) | value;
            Integer combined = dictionary.get(key);
            if (combined != null) {
                prefix = combined;
                continue;
            }

            bits.write(prefix, codeSize);
            if (nextCode < 4096) {
                dictionary.put(key, nextCode++);
                if (nextCode == (1 << codeSize) && codeSize < 12) codeSize++;
            } else {
                bits.write(clearCode, codeSize);
                dictionary.clear();
                codeSize = 9;
                nextCode = 258;
            }
            prefix = value;
        }
        bits.write(prefix, codeSize);
        bits.write(endCode, codeSize);
        return bits.finish();
    }

    private void writeShort(int value) throws IOException {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }

    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        previousPixels=null;
        out.write(0x3B);
        out.flush();
    }

    private static final class BitWriter {
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private int buffer;
        private int bitCount;

        void write(int code, int bits) {
            buffer |= code << bitCount;
            bitCount += bits;
            while (bitCount >= 8) {
                bytes.write(buffer & 0xFF);
                buffer >>>= 8;
                bitCount -= 8;
            }
        }

        byte[] finish() {
            if (bitCount > 0) bytes.write(buffer & 0xFF);
            return bytes.toByteArray();
        }
    }
}
