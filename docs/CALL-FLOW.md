# SIP Call Flow

## Inbound Call Sequence

```
  SIP Client                    SIP AI Agent                   OpenAI APIs
      │                              │                              │
      │──── INVITE (SDP offer) ────►│                              │
      │                              │                              │
      │◄─── 100 Trying ────────────│                              │
      │                              │  Parse remote SDP            │
      │                              │  Allocate RTP port           │
      │                              │  Create SDP answer           │
      │                              │  Start MediaSession          │
      │◄─── 180 Ringing ───────────│                              │
      │                              │                              │
      │◄─── 200 OK (SDP answer) ───│                              │
      │                              │                              │
      │──── ACK ───────────────────►│                              │
      │                              │  Call established            │
      │                              │                              │
      │═══ RTP (PCMU audio) ═══════►│                              │
      │                              │  Buffer audio                │
      │                              │  Detect silence...           │
      │                              │                              │
      │                              │── WAV audio ────────────────►│ Whisper
      │                              │◄─ Transcription ────────────│
      │                              │                              │
      │                              │── Chat message ─────────────►│ GPT-4
      │                              │◄─ Response ─────────────────│
      │                              │                              │
      │                              │── Text ─────────────────────►│ TTS
      │                              │◄─ PCM audio ────────────────│
      │                              │                              │
      │◄══ RTP (PCMU audio) ═══════│  Convert PCM→μlaw, send RTP  │
      │                              │                              │
      │  (repeat for each utterance) │                              │
      │                              │                              │
      │──── BYE ───────────────────►│                              │
      │◄─── 200 OK ────────────────│  Stop MediaSession            │
      │                              │  Clean up resources          │
```

## Audio Pipeline Detail

```
Caller speaks → RTP packets (160 bytes PCMU per 20ms)
                     │
                     ▼
              MediaSession buffers audio
                     │
                     ▼ (silence detected, ~1.5s)
              AudioConverter: μ-law → PCM16 → WAV
                     │
                     ▼
              Whisper API → transcription text
                     │
                     ▼
              LLM API → response text
                     │
                     ▼
              TTS API → raw PCM (24kHz, 16-bit)
                     │
                     ▼
              AudioConverter: resample 24k→8k, PCM→μ-law
                     │
                     ▼
              RtpHandler: send 160-byte packets every 20ms
                     │
                     ▼
              Caller hears response
```
