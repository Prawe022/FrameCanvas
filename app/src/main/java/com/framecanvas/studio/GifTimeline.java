package com.framecanvas.studio;

import java.util.ArrayList;
import java.util.List;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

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
            // Some encoders (including a few Android encoders) insert harmless
            // zero padding between top-level GIF blocks.  Do not mistake it for
            // the end of the animation.
            if (marker == 0x00) continue;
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
            } else {
                // Be tolerant of non-standard padding, but never scan through
                // arbitrary compressed image data (that is consumed above).
                continue;
            }
        }
        int[] t = new int[times.size()], d = new int[delays.size()];
        for (int i = 0; i < t.length; i++) { t[i] = times.get(i); d[i] = delays.get(i); }
        return new GifTimeline(t, d);
    }

    public static GifTimeline parse(File file)throws IOException{
        try(BufferedInputStream in=new BufferedInputStream(new FileInputStream(file),64*1024)){return parse(in);}
    }

    /** Reads GIF timing metadata only.  It never stores the GIF payload in RAM. */
    public static GifTimeline parse(java.io.InputStream source)throws IOException{
        List<Integer> times=new ArrayList<>(),delays=new ArrayList<>();int time=0,pendingDelay=100;
        BufferedInputStream in=source instanceof BufferedInputStream?(BufferedInputStream)source:new BufferedInputStream(source,64*1024);
        {
            byte[] header=new byte[13];if(readFully(in,header,13)<13)return empty();int packed=header[10]&255;if((packed&0x80)!=0)skipFully(in,3L*(1<<((packed&7)+1)));
            while(true){int marker=in.read();if(marker<0||marker==0x3B)break;if(marker==0x00)continue;if(marker==0x21){int label=in.read();if(label<0)break;if(label==0xF9){int size=in.read();if(size<0)break;byte[] block=new byte[size];if(readFully(in,block,size)<size)break;if(size>=4){int hundredths=(block[1]&255)|((block[2]&255)<<8);pendingDelay=hundredths==0?100:Math.max(10,hundredths*10);}in.read();}else skipBlocks(in);}else if(marker==0x2C){byte[] descriptor=new byte[9];if(readFully(in,descriptor,9)<9)break;int imagePacked=descriptor[8]&255;if((imagePacked&0x80)!=0)skipFully(in,3L*(1<<((imagePacked&7)+1)));if(in.read()<0)break;skipBlocks(in);times.add(time);delays.add(pendingDelay);time+=pendingDelay;pendingDelay=100;}else continue;}
        }
        int[] t=new int[times.size()],d=new int[delays.size()];for(int i=0;i<t.length;i++){t[i]=times.get(i);d[i]=delays.get(i);}return new GifTimeline(t,d);
    }

    /** Returns logical GIF canvas size from the 10-byte header only. */
    public static int[] dimensions(java.io.InputStream source)throws IOException{
        byte[] header=new byte[10];if(readFully(source,header,10)<10)throw new IOException("GIF 文件不完整");
        if(header[0]!='G'||header[1]!='I'||header[2]!='F')throw new IOException("不是 GIF 文件");
        int width=(header[6]&255)|((header[7]&255)<<8),height=(header[8]&255)|((header[9]&255)<<8);
        if(width<=0||height<=0)throw new IOException("GIF 尺寸无效");return new int[]{width,height};
    }
    private static int readFully(java.io.InputStream in,byte[] out,int length)throws IOException{int at=0,n;while(at<length&&(n=in.read(out,at,length-at))>0)at+=n;return at;}
    private static void skipFully(java.io.InputStream in,long count)throws IOException{while(count>0){long n=in.skip(count);if(n>0)count-=n;else if(in.read()<0)break;else count--;}}
    private static void skipBlocks(java.io.InputStream in)throws IOException{while(true){int size=in.read();if(size<=0)break;skipFully(in,size);}}

    private static int skipBlocks(byte[] bytes, int p) {
        while (p < bytes.length) { int size = u8(bytes, p++); if (size == 0) break; p = Math.min(bytes.length, p + size); }
        return p;
    }
    private static int u8(byte[] value, int index) { return value[index] & 0xFF; }
    private static GifTimeline empty() { return new GifTimeline(new int[0], new int[0]); }
}
