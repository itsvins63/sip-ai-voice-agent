package com.sipai.voiceagent;

import com.sipai.voiceagent.ai.AiPipeline;
import com.sipai.voiceagent.config.AppConfig;
import com.sipai.voiceagent.sip.SipServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Main entry point for the SIP AI Voice Agent.
 *
 * Starts a JAIN-SIP server that accepts inbound calls,
 * processes audio through an AI pipeline (STT → LLM → TTS),
 * and streams responses back to the caller via RTP.
 */
public class SipAiVoiceAgent {
    private static final Logger log = LoggerFactory.getLogger(SipAiVoiceAgent.class);

    public static void main(String[] args) {
        log.info("=== SIP AI Voice Agent starting ===");

        try {
            // Load configuration
            AppConfig config = new AppConfig();

            // Validate required config
            if (config.getApiKey().isBlank()) {
                log.error("API key not configured. Set OPENAI_API_KEY or GROQ_API_KEY in .env or environment.");
                System.exit(1);
            }

            // Create AI pipeline
            AiPipeline aiPipeline = new AiPipeline(config);

            // Create and start SIP server
            SipServer sipServer = new SipServer(config, aiPipeline);
            sipServer.start();

            // Shutdown hook
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                log.info("Shutting down...");
                sipServer.stop();
                log.info("=== SIP AI Voice Agent stopped ===");
            }));

            log.info("=== SIP AI Voice Agent ready ===");
            log.info("Listening for SIP calls on {}:{}/{}",
                    config.getSipHost(), config.getSipPort(), config.getSipTransport());
            log.info("AI Provider: {} (model: {})", config.getAiProvider(), config.getLlmModel());

            // Keep main thread alive
            Thread.currentThread().join();

        } catch (Exception e) {
            log.error("Fatal error starting SIP AI Voice Agent", e);
            System.exit(1);
        }
    }
}
