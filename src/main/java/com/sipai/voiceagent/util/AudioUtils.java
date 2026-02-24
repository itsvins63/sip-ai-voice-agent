package com.sipai.voiceagent.util;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Audio utility functions for format conversion.
 */
public class AudioUtils {

    // μ-law compression/expansion tables
    private static final int BIAS = 0x84;
    private static final int CLIP = 32635;
    private static final int[] EXP_TABLE = {
        0, 132, 396, 924, 1980, 4092, 8316, 16764
    };

    /**
     * Encode a 16-bit linear PCM sample to 8-bit μ-law.
     */
    public static byte linearToUlaw(short sample) {
        int sign = (sample >> 8) & 0x80;
        if (sign != 0) sample = (short) -sample;
        if (sample > CLIP) sample = CLIP;
        sample = (short) (sample + BIAS);

        int exponent = 7;
        for (int expMask = 0x4000; (sample & expMask) == 0 && exponent > 0; exponent--, expMask >>= 1) {
        }

        int mantissa = (sample >> (exponent + 3)) & 0x0F;
        byte ulawByte = (byte) ~(sign | (exponent << 4) | mantissa);
        return ulawByte;
    }

    /**
     * Decode an 8-bit μ-law sample to 16-bit linear PCM.
     */
    public static short ulawToLinear(byte ulawByte) {
        int ulaw = ~ulawByte & 0xFF;
        int sign = ulaw & 0x80;
        int exponent = (ulaw >> 4) & 0x07;
        int mantissa = ulaw & 0x0F;
        int sample = EXP_TABLE[exponent] + (mantissa << (exponent + 3));
        if (sign != 0) sample = -sample;
        return (short) sample;
    }

    /**
     * Convert a buffer of μ-law bytes to 16-bit PCM (little-endian).
     */
    public static byte[] ulawToPcm16(byte[] ulaw) {
        byte[] pcm = new byte[ulaw.length * 2];
        ByteBuffer buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
        for (byte b : ulaw) {
            buf.putShort(ulawToLinear(b));
        }
        return pcm;
    }

    /**
     * Convert 16-bit PCM (little-endian) to μ-law bytes.
     */
    public static byte[] pcm16ToUlaw(byte[] pcm) {
        byte[] ulaw = new byte[pcm.length / 2];
        ByteBuffer buf = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < ulaw.length; i++) {
            ulaw[i] = linearToUlaw(buf.getShort());
        }
        return ulaw;
    }

    /**
     * Wrap raw PCM16 mono 8kHz data in a WAV header.
     */
    public static byte[] wrapInWav(byte[] pcmData, int sampleRate, int bitsPerSample, int channels) {
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        int dataSize = pcmData.length;
        int chunkSize = 36 + dataSize;

        ByteArrayOutputStream bos = new ByteArrayOutputStream(44 + dataSize);
        try (DataOutputStream dos = new DataOutputStream(bos)) {
            // RIFF header
            dos.writeBytes("RIFF");
            dos.writeInt(Integer.reverseBytes(chunkSize));
            dos.writeBytes("WAVE");

            // fmt chunk
            dos.writeBytes("fmt ");
            dos.writeInt(Integer.reverseBytes(16)); // chunk size
            dos.writeShort(Short.reverseBytes((short) 1)); // PCM format
            dos.writeShort(Short.reverseBytes((short) channels));
            dos.writeInt(Integer.reverseBytes(sampleRate));
            dos.writeInt(Integer.reverseBytes(byteRate));
            dos.writeShort(Short.reverseBytes((short) blockAlign));
            dos.writeShort(Short.reverseBytes((short) bitsPerSample));

            // data chunk
            dos.writeBytes("data");
            dos.writeInt(Integer.reverseBytes(dataSize));
            dos.write(pcmData);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bos.toByteArray();
    }

    /**
     * Check if audio buffer is mostly silence (below energy threshold).
     */
    public static boolean isSilence(byte[] ulawData, int threshold) {
        if (ulawData == null || ulawData.length == 0) return true;
        long energy = 0;
        for (byte b : ulawData) {
            short sample = ulawToLinear(b);
            energy += (long) sample * sample;
        }
        double rms = Math.sqrt((double) energy / ulawData.length);
        return rms < threshold;
    }

    /**
     * Resample PCM 16-bit audio from one sample rate to another (simple linear interpolation).
     */
    public static byte[] resample(byte[] pcmData, int fromRate, int toRate) {
        if (fromRate == toRate) return pcmData;
        int srcSamples = pcmData.length / 2;
        int dstSamples = (int) ((long) srcSamples * toRate / fromRate);
        ByteBuffer src = ByteBuffer.wrap(pcmData).order(ByteOrder.LITTLE_ENDIAN);
        byte[] result = new byte[dstSamples * 2];
        ByteBuffer dst = ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN);

        for (int i = 0; i < dstSamples; i++) {
            double srcPos = (double) i * fromRate / toRate;
            int idx = (int) srcPos;
            double frac = srcPos - idx;
            short s1 = (idx < srcSamples) ? src.getShort(idx * 2) : 0;
            short s2 = (idx + 1 < srcSamples) ? src.getShort((idx + 1) * 2) : s1;
            short sample = (short) (s1 + frac * (s2 - s1));
            dst.putShort(sample);
        }
        return result;
    }
}
