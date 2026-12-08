package com.framecanvas.studio;

import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.FileDescriptor;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

public final class Mp4Encoder {
    private Mp4Encoder() { }

    public interface ProgressListener { void onProgress(int percent); }

    public static void encode(FileDescriptor descriptor, List<AnimationFrame> frames, int fps) throws Exception {
        encode(descriptor, frames, fps, null);
    }

    public static void encode(FileDescriptor descriptor, List<AnimationFrame> frames, int fps,
                              ProgressListener progress) throws Exception {
        int sourceWidth = frames.get(0).width();
        int sourceHeight = frames.get(0).height();
        int width = sourceWidth & ~1;
        int height = sourceHeight & ~1;
        if (width < 2 || height < 2) throw new IOException("画布尺寸过小");
        fps = Math.max(1, Math.min(60, fps));

        MediaCodec codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        MediaCodecInfo.CodecCapabilities capabilities = codec.getCodecInfo()
                .getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC);
        int colorFormat = chooseColorFormat(capabilities.colorFormats);
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat);
        format.setInteger(MediaFormat.KEY_BIT_RATE, Math.max(1_500_000, width * height * 5));
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        format.setInteger(MediaFormat.KEY_PRIORITY, 0);
        MediaCodecInfo.EncoderCapabilities encoderCapabilities=capabilities.getEncoderCapabilities();
        if(encoderCapabilities.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR))
            format.setInteger(MediaFormat.KEY_BITRATE_MODE,MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);

        MediaMuxer muxer = new MediaMuxer(descriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        State state = new State(codec, muxer);
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            long frameIndex = 0;
            YuvBuffer yuvBuffer=new YuvBuffer(width,height);
            int lastProgress=-1;
            for (int frameNumber = 0; frameNumber < frames.size(); frameNumber++) {
                AnimationFrame frame = frames.get(frameNumber);
                Bitmap composite = frame.composite(0xFFFFFFFF);
                Bitmap prepared = composite;
                if (composite.getWidth() != width || composite.getHeight() != height) {
                    prepared = Bitmap.createBitmap(composite, 0, 0, width, height);
                }
                byte[] yuv = toYuv420(prepared, colorFormat,yuvBuffer);
                int repeats = Math.max(1, Math.round(frame.durationMs * fps / 1000f));
                for (int i = 0; i < repeats; i++) {
                    queue(codec, state, yuv, frameIndex * 1_000_000L / fps, 0);
                    frameIndex++;
                }
                if (prepared != composite) prepared.recycle();
                composite.recycle();
                frame.cacheAndRelease();
                int currentProgress=5+(frameNumber+1)*90/frames.size();
                if(progress!=null&&currentProgress!=lastProgress){progress.onProgress(currentProgress);lastProgress=currentProgress;}
            }
            queue(codec, state, new byte[0], frameIndex * 1_000_000L / fps, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
            drain(state, true);
            if (progress != null) progress.onProgress(100);
        } finally {
            try { codec.stop(); } catch (Exception ignored) { }
            codec.release();
            if (state.muxerStarted) {
                try { muxer.stop(); } catch (Exception ignored) { }
            }
            muxer.release();
        }
    }

    private static int chooseColorFormat(int[] formats) throws IOException {
        for (int value : formats) if (value == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar) return value;
        for (int value : formats) if (value == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) return value;
        for (int value : formats) if (value == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible) return value;
        throw new IOException("设备编码器不支持 YUV420");
    }

    private static void queue(MediaCodec codec, State state, byte[] data, long ptsUs, int flags) throws Exception {
        while (true) {
            int index = codec.dequeueInputBuffer(10_000);
            if (index >= 0) {
                ByteBuffer input = codec.getInputBuffer(index);
                if (input == null) throw new IOException("无法取得视频编码缓冲区");
                input.clear();
                input.put(data);
                codec.queueInputBuffer(index, 0, data.length, ptsUs, flags);
                drain(state, false);
                return;
            }
            drain(state, false);
        }
    }

    private static void drain(State state, boolean end) throws Exception {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int idle = 0;
        while (true) {
            int index = state.codec.dequeueOutputBuffer(info, end ? 20_000 : 0);
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!end || ++idle > 100) return;
            } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (state.muxerStarted) throw new IOException("视频格式重复变化");
                state.track = state.muxer.addTrack(state.codec.getOutputFormat());
                state.muxer.start();
                state.muxerStarted = true;
            } else if (index >= 0) {
                ByteBuffer output = state.codec.getOutputBuffer(index);
                if (output == null) throw new IOException("无法取得视频输出缓冲区");
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                if (info.size > 0) {
                    if (!state.muxerStarted) throw new IOException("视频封装器尚未启动");
                    output.position(info.offset);
                    output.limit(info.offset + info.size);
                    state.muxer.writeSampleData(state.track, output, info);
                }
                boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                state.codec.releaseOutputBuffer(index, false);
                if (eos) return;
            }
        }
    }

    private static byte[] toYuv420(Bitmap bitmap, int colorFormat,YuvBuffer buffer) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int[] pixels = buffer.pixels;
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        byte[] yuv = buffer.yuv;
        int frameSize = width * height;
        int yIndex = 0;
        boolean semiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar;
        for (int y = 0; y < height; y++) {
            int row=y*width;
            for (int x = 0; x < width; x++) {
                int color = pixels[row+x];
                int r = (color >> 16) & 0xFF;
                int g = (color >> 8) & 0xFF;
                int b = color & 0xFF;
                int yy = ((66 * r + 129 * g + 25 * b + 128) >> 8) + 16;
                yuv[yIndex++] = (byte) clamp(yy);
            }
        }
        int uIndex=frameSize,vIndex=frameSize+frameSize/4,uvIndex=frameSize;
        for(int y=0;y<height;y+=2){
            int row=y*width;
            for(int x=0;x<width;x+=2){
                int color=pixels[row+x];
                int r=(color>>16)&0xFF,g=(color>>8)&0xFF,b=color&0xFF;
                int uu = ((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128;
                int vv = ((112 * r - 94 * g - 18 * b + 128) >> 8) + 128;
                if(semiPlanar){yuv[uvIndex++]=(byte)clamp(uu);yuv[uvIndex++]=(byte)clamp(vv);}
                else{yuv[uIndex++]=(byte)clamp(uu);yuv[vIndex++]=(byte)clamp(vv);}
            }
        }
        return yuv;
    }

    private static int clamp(int value) { return Math.max(0, Math.min(255, value)); }

    private static final class YuvBuffer {
        final int[] pixels;
        final byte[] yuv;
        YuvBuffer(int width,int height){pixels=new int[width*height];yuv=new byte[width*height*3/2];}
    }

    private static final class State {
        final MediaCodec codec;
        final MediaMuxer muxer;
        boolean muxerStarted;
        int track = -1;
        State(MediaCodec codec, MediaMuxer muxer) { this.codec = codec; this.muxer = muxer; }
    }
}
