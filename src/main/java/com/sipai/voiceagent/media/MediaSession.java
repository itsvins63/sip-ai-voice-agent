package com.sipai.voiceagent.media;

import com.sipai.voiceagent.ai.AiPipeline;
import com.sipai.voiceagent.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Per-call media state. Manages audio buffering and AI pipeline interaction.
 */
public class MediaSession {
    private static final Logger log = LoggerFactory.getLogger(MediaSession.class);

    private final String callId;
    private final RtpHandler rtpHandler;
    private final AudioConverter audioConverter;
    private final AiPipeline aiPipeline;
    private final AppConfig config;

    private final ByteArrayOutputStream audioBuffer = new ByteArrayOutputStream();
    private final AtomicBoolean active = new AtomicBoolean(false);
    private final AtomicBoolean processing = new AtomicBoolean(false);

    private long lastVoiceTimestamp = 0;
    private long recordingStartTime = 0;
    private int silentFrameCount = 0;

    // 160 bytes per 20ms frame at 8kHz μ-law
    private static final int FRAME_SIZE = 160;
    private static final int SILENCE_FRAMES_THRESHOLD = 75; // ~1.5 seconds at 20ms/frame

    public MediaSession(String callId, int localPort, String remoteHost, int remotePort,
                        AiPipeline aiPipeline, AppConfig config) {
        this.callId = callId;
        this.audioConverter = new AudioConverter();
        this.aiPipeline = aiPipeline;
        this.config = config;
        this.rtpHandler = new RtpHandler(localPort, remoteHost, remotePort, this::onAudioReceived);
    }

    public void start() {
        active.set(true);
        rtpHandler.start();
        log.info("[{}] Media session started", callId);
    }

    public void stop() {
        active.set(false);
        rtpHandler.stop();
        log.info("[{}] Media session stopped", callId);
    }

    public void updateRemote(String host, int port) {
        rtpHandler.setRemoteAddress(host, port);
    }

    /**
     * Called by RtpHandler when audio data arrives.
     */
    private void onAudioReceived(byte[] ulawPayload) {
        if (!active.get()) return;

        boolean silence = audioConverter.isSilence(ulawPayload);

        if (!silence) {
            silentFrameCount = 0;
            if (audioBuffer.size() == 0) {
                recordingStartTime = System.currentTimeMillis();
            }
            lastVoiceTimestamp = System.currentTimeMillis();
            synchronized (audioBuffer) {
                audioBuffer.write(ulawPayload, 0, ulawPayload.length);
            }
        } else {
            silentFrameCount++;

            // If we have buffered audio and enough silence has passed, process it
            if (audioBuffer.size() > 0) {
                synchronized (audioBuffer) {
                    audioBuffer.write(ulawPayload, 0, ulawPayload.length);
                }

                boolean silenceTimeout = silentFrameCount >= SILENCE_FRAMES_THRESHOLD;
                boolean maxDuration = (System.currentTimeMillis() - recordingStartTime) > config.getMaxRecordingMs();

                if ((silenceTimeout || maxDuration) && !processing.get()) {
                    processBufferedAudio();
                }
            }
        }
    }

    private void processBufferedAudio() {
        byte[] audioData;
        synchronized (audioBuffer) {
            audioData = audioBuffer.toByteArray();
            audioBuffer.reset();
        }

        if (audioData.length < FRAME_SIZE * 5) {
            // Too short, probably noise
            log.debug("[{}] Audio too short ({} bytes), skipping", callId, audioData.length);
            return;
        }

        processing.set(true);
        silentFrameCount = 0;

        // Process in a virtual thread to not block RTP receiving
        Thread.startVirtualThread(() -> {
            try {
                log.info("[{}] Processing {} bytes of audio", callId, audioData.length);

                // Convert μ-law to WAV for Whisper
                byte[] wavData = audioConverter.ulawToWav(audioData);

                // Run AI pipeline: STT → LLM → TTS
                byte[] ttsAudio = aiPipeline.process(callId, wavData);

                if (ttsAudio != null && ttsAudio.length > 0) {
                    // TTS returns 24kHz 16-bit PCM; convert to 8kHz μ-law
                    byte[] ulawResponse = audioConverter.pcmToUlaw(ttsAudio, 24000);

                    // Send back via RTP
                    sendAudioResponse(ulawResponse);
                }
            } catch (Exception e) {
                log.error("[{}] Error processing audio pipeline", callId, e);
            } finally {
                processing.set(false);
            }
        });
    }

    /**
     * Send μ-law audio back as RTP packets (160 bytes per 20ms packet).
     */
    private void sendAudioResponse(byte[] ulawData) {
        int offset = 0;
        int sequenceNumber = 0;
        int timestamp = 0;

        while (offset < ulawData.length && active.get()) {
            int len = Math.min(FRAME_SIZE, ulawData.length - offset);
            byte[] frame = new byte[len];
            System.arraycopy(ulawData, offset, frame, 0, len);

            rtpHandler.sendPacket(frame, sequenceNumber, timestamp);

            offset += len;
            sequenceNumber++;
            timestamp += FRAME_SIZE; // 160 samples = 20ms at 8kHz

            // Pace the sending at ~20ms intervals
            try {
                Thread.sleep(20);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        log.info("[{}] Finished sending {} bytes of audio response", callId, ulawData.length);
    }

    public int getLocalPort() {
        return rtpHandler.getLocalPort();
    }

    public boolean isActive() {
        return active.get();
    }
}
