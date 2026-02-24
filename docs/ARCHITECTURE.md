# Architecture

## System Overview

```
                          ┌─────────────────────────────────────────┐
                          │          SIP AI Voice Agent              │
                          │                                         │
┌──────────┐  INVITE/BYE  │  ┌───────────┐    ┌──────────────┐     │
│          │◄─────────────►│  │ SipServer │───►│SipCallHandler│     │
│   SIP    │   SIP/UDP     │  └───────────┘    └──────┬───────┘     │
│  Client  │               │                          │             │
│          │  RTP/PCMU     │  ┌───────────┐    ┌──────┴───────┐     │
│          │◄─────────────►│  │RtpHandler │◄──►│ MediaSession │     │
└──────────┘   UDP         │  └───────────┘    └──────┬───────┘     │
                          │                          │             │
                          │                   ┌──────┴───────┐     │
                          │                   │  AiPipeline   │     │
                          │                   └──────┬───────┘     │
                          │          ┌───────────────┼────────┐    │
                          │          ▼               ▼        ▼    │
                          │   ┌────────────┐  ┌─────────┐ ┌─────┐ │
                          │   │SpeechToText│  │LlmClient│ │ TTS │ │
                          │   └─────┬──────┘  └────┬────┘ └──┬──┘ │
                          └─────────┼──────────────┼─────────┼────┘
                                    ▼              ▼         ▼
                              ┌──────────┐  ┌──────────┐ ┌──────────┐
                              │  Whisper  │  │GPT-4/Groq│ │OpenAI TTS│
                              │   API     │  │   API    │ │   API    │
                              └──────────┘  └──────────┘ └──────────┘
```

## Components

### SIP Layer (`sip/`)
- **SipServer** — JAIN-SIP stack initialization, SipListener implementation, routes requests to SipCallHandler
- **SipCallHandler** — Processes INVITE (call setup), ACK (call confirm), BYE (call teardown), CANCEL. Manages per-call MediaSession instances
- **SdpManager** — Creates SDP answers with PCMU codec, parses remote SDP to extract RTP endpoint

### Media Layer (`media/`)
- **RtpHandler** — DatagramSocket-based RTP send/receive. Parses RTP headers (v2), extracts PCMU payload, sends paced RTP packets
- **MediaSession** — Per-call state machine. Buffers incoming audio, detects silence boundaries, triggers AI pipeline, sends TTS audio back
- **AudioConverter** — Bridges μ-law ↔ PCM formats. Converts to WAV for Whisper, converts TTS PCM output to μ-law for RTP

### AI Layer (`ai/`)
- **SpeechToText** — OpenAI Whisper API client. Sends WAV, receives transcription
- **LlmClient** — OpenAI/Groq Chat Completions client. Maintains per-call conversation history
- **TextToSpeech** — OpenAI TTS API client. Requests raw PCM format (24kHz) to avoid MP3 decoding
- **AiPipeline** — Orchestrator that chains STT → LLM → TTS with timing metrics

### Support (`config/`, `util/`)
- **AppConfig** — Loads from .env and environment variables with sensible defaults
- **AudioUtils** — μ-law encode/decode tables, WAV header creation, resampling, silence detection
