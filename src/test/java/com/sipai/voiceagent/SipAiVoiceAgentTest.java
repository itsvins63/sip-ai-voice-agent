package com.sipai.voiceagent;

import com.sipai.voiceagent.media.AudioConverter;
import com.sipai.voiceagent.util.AudioUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SipAiVoiceAgentTest {

    @Test
    void testUlawToLinearRoundtrip() {
        for (short sample = -32000; sample < 32000; sample += 100) {
            byte ulaw = AudioUtils.linearToUlaw(sample);
            short recovered = AudioUtils.ulawToLinear(ulaw);
            // μ-law is lossy, but should be within reasonable range
            assertTrue(Math.abs(sample - recovered) < 1000,
                    "Sample " + sample + " recovered as " + recovered);
        }
    }

    @Test
    void testUlawToPcm16Length() {
        byte[] ulaw = new byte[160]; // 20ms frame
        byte[] pcm = AudioUtils.ulawToPcm16(ulaw);
        assertEquals(320, pcm.length, "PCM should be 2x μ-law length");
    }

    @Test
    void testPcm16ToUlawLength() {
        byte[] pcm = new byte[320];
        byte[] ulaw = AudioUtils.pcm16ToUlaw(pcm);
        assertEquals(160, ulaw.length, "μ-law should be half PCM length");
    }

    @Test
    void testWrapInWav() {
        byte[] pcm = new byte[16000]; // 1 second of 8kHz 16-bit
        byte[] wav = AudioUtils.wrapInWav(pcm, 8000, 16, 1);
        assertEquals(44 + pcm.length, wav.length, "WAV = 44 byte header + data");
        // Check RIFF header
        assertEquals('R', (char) wav[0]);
        assertEquals('I', (char) wav[1]);
        assertEquals('F', (char) wav[2]);
        assertEquals('F', (char) wav[3]);
    }

    @Test
    void testSilenceDetection() {
        // All 0xFF in μ-law is near-silence
        byte[] silence = new byte[160];
        java.util.Arrays.fill(silence, (byte) 0xFF);
        assertTrue(AudioUtils.isSilence(silence, 100));
    }

    @Test
    void testAudioConverterUlawToWav() {
        AudioConverter converter = new AudioConverter();
        byte[] ulaw = new byte[8000]; // 1 second
        byte[] wav = converter.ulawToWav(ulaw);
        assertNotNull(wav);
        assertTrue(wav.length > 44);
    }

    @Test
    void testResampleIdentity() {
        byte[] pcm = new byte[100];
        for (int i = 0; i < pcm.length; i++) pcm[i] = (byte) i;
        byte[] result = AudioUtils.resample(pcm, 8000, 8000);
        assertArrayEquals(pcm, result);
    }
}
