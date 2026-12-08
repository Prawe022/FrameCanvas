package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.graphics.Color;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Small, dependency-free GIF89a encoder using a fixed 3-3-2 RGB palette.
 * It favors predictable memory use over photographic color accuracy.
 */
public final class GifEncoder implements AutoCloseable {
    private final OutputStream out;
    private final int width;
    private final int height;
    private final int delayCs;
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

        writeGraphicControlExtension(Math.max(2, Math.round(delayMs / 10f)));
        writeImageDescriptor();
        byte[] indexed = quantize(bitmap);
        byte[] compressed = lzwCompress(indexed);
        out.write(8); // LZW minimum code size
        int offset = 0;
        while (offset < compressed.length) {
            int length = Math.min(255, compressed.length - offset);
            out.write(length);
            out.write(compressed, offset, length);
            offset += length;
        }
        out.write(0);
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

    private void writeImageDescriptor() throws IOException {
        out.write(0x2C);
        writeShort(0);
        writeShort(0);
        writeShort(width);
        writeShort(height);
        out.write(0); // use global color table, no interlace
    }

    private byte[] quantize(Bitmap bitmap) {
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        byte[] result = new byte[pixels.length];
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int r = Color.red(color) >> 5;
            int g = Color.green(color) >> 5;
            int b = Color.blue(color) >> 6;
            result[i] = (byte) ((r << 5) | (g << 2) | b);
        }
        return result;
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
