package com.sipai.voiceagent.media;

import com.sipai.voiceagent.util.AudioUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Converts between SIP-side μ-law audio and AI-side PCM formats.
 */
public class AudioConverter {
    private static final Logger log = LoggerFactory.getLogger(AudioConverter.class);

    private static final int SIP_SAMPLE_RATE = 8000;
    private static final int AI_SAMPLE_RATE = 16000; // Whisper prefers 16kHz but accepts 8kHz WAV fine

    /**
     * Convert μ-law RTP payload to WAV bytes suitable for Whisper API.
     * Returns a complete WAV file (8kHz, 16-bit, mono).
     */
    public byte[] ulawToWav(byte[] ulawData) {
        byte[] pcm16 = AudioUtils.ulawToPcm16(ulawData);
        return AudioUtils.wrapInWav(pcm16, SIP_SAMPLE_RATE, 16, 1);
    }

    /**
     * Convert raw PCM 24kHz (OpenAI TTS output) to μ-law 8kHz for RTP.
     * OpenAI TTS with pcm format returns 24kHz 16-bit mono PCM.
     */
    public byte[] pcmToUlaw(byte[] pcmData, int sourceSampleRate) {
        byte[] resampled = AudioUtils.resample(pcmData, sourceSampleRate, SIP_SAMPLE_RATE);
        return AudioUtils.pcm16ToUlaw(resampled);
    }

    /**
     * Convert MP3 bytes to μ-law. Since we don't have an MP3 decoder in pure Java,
     * we request PCM from TTS API directly. This is a fallback using javax.sound if available.
     */
    public byte[] mp3ToUlaw(byte[] mp3Data) {
        // For the MVP, we request raw PCM from the TTS API (response_format=pcm)
        // which gives us 24kHz 16-bit mono PCM directly, avoiding MP3 decode.
        // This method exists as a placeholder for future MP3 support.
        log.warn("MP3 to μ-law conversion not implemented; use PCM format from TTS API");
        return new byte[0];
    }

    /**
     * Check if audio data represents silence.
     */
    public boolean isSilence(byte[] ulawData) {
        return AudioUtils.isSilence(ulawData, 100);
    }
}
