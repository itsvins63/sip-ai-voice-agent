package com.sipai.voiceagent.ai;

import com.sipai.voiceagent.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Orchestrates the STT → LLM → TTS pipeline.
 */
public class AiPipeline {
    private static final Logger log = LoggerFactory.getLogger(AiPipeline.class);

    private final SpeechToText stt;
    private final LlmClient llm;
    private final TextToSpeech tts;

    public AiPipeline(AppConfig config) {
        this.stt = new SpeechToText(config);
        this.llm = new LlmClient(config);
        this.tts = new TextToSpeech(config);
    }

    /**
     * Process audio through the full pipeline:
     * 1. Speech-to-Text (Whisper)
     * 2. LLM chat completion
     * 3. Text-to-Speech
     *
     * @param callId  Call identifier for conversation tracking
     * @param wavData WAV audio bytes from the caller
     * @return Raw PCM audio bytes (24kHz, 16-bit, mono) for TTS response, or null
     */
    public byte[] process(String callId, byte[] wavData) {
        long startTime = System.currentTimeMillis();

        // Step 1: Speech-to-Text
        log.info("[{}] Step 1: Running STT...", callId);
        String transcription = stt.transcribe(wavData);
        if (transcription == null || transcription.isBlank()) {
            log.warn("[{}] STT returned empty transcription", callId);
            return null;
        }
        long sttTime = System.currentTimeMillis() - startTime;
        log.info("[{}] STT completed in {}ms: '{}'", callId, sttTime, transcription);

        // Step 2: LLM
        log.info("[{}] Step 2: Running LLM...", callId);
        long llmStart = System.currentTimeMillis();
        String response = llm.chat(callId, transcription);
        if (response == null || response.isBlank()) {
            log.warn("[{}] LLM returned empty response", callId);
            return null;
        }
        long llmTime = System.currentTimeMillis() - llmStart;
        log.info("[{}] LLM completed in {}ms: '{}'", callId, llmTime, response);

        // Step 3: Text-to-Speech
        log.info("[{}] Step 3: Running TTS...", callId);
        long ttsStart = System.currentTimeMillis();
        byte[] audioResponse = tts.synthesize(response);
        if (audioResponse == null || audioResponse.length == 0) {
            log.warn("[{}] TTS returned empty audio", callId);
            return null;
        }
        long ttsTime = System.currentTimeMillis() - ttsStart;

        long totalTime = System.currentTimeMillis() - startTime;
        log.info("[{}] Pipeline completed in {}ms (STT={}ms, LLM={}ms, TTS={}ms), audio={} bytes",
                callId, totalTime, sttTime, llmTime, ttsTime, audioResponse.length);

        return audioResponse;
    }

    /**
     * Clean up resources for a completed call.
     */
    public void endCall(String callId) {
        llm.clearHistory(callId);
        log.info("[{}] AI pipeline resources cleaned up", callId);
    }
}
