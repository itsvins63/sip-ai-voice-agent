# Design Decisions

## Technology Choices

### JAIN-SIP (javax.sip)
The NIST reference implementation of JAIN-SIP provides a complete, standards-compliant SIP stack in pure Java. It handles SIP parsing, transaction state machines, and transport — we focus on call logic.

### Plain DatagramSocket for RTP
Rather than pulling in a complex RTP library, we use raw DatagramSocket with manual RTP header construction. For an MVP handling PCMU at 8kHz, the RTP format is simple enough (12-byte header + payload). This avoids dependency complexity and gives full control over timing.

### OpenAI APIs for AI
- **Whisper** — Best-in-class STT, handles noisy telephony audio well
- **GPT-4o** — Low latency, high quality responses
- **TTS** — Native `pcm` output format avoids MP3 decoding entirely

### Groq as Alternative LLM
Groq offers significantly lower latency for LLM inference. The architecture supports swapping providers via a single env var while keeping STT/TTS on OpenAI (Groq doesn't offer those).

## Key Design Tradeoffs

### Silence-based turn detection vs. VAD
We use simple energy-based silence detection (RMS threshold on μ-law samples) rather than a proper Voice Activity Detector. This is simpler but less accurate — it can be fooled by background noise or miss soft speech. A production system should integrate WebRTC VAD or similar.

### Batch STT vs. Streaming
We buffer complete utterances and send them to Whisper in batch. This adds latency (~1.5s silence detection + API round-trip) but is much simpler than streaming STT. The total pipeline latency is typically 2-4 seconds.

### PCM TTS Output
By requesting `response_format=pcm` from OpenAI TTS, we get raw 24kHz 16-bit PCM. This avoids needing an MP3 decoder in Java (which would require javax.sound or a native library). We resample from 24kHz to 8kHz using linear interpolation.

### Virtual Threads for Pipeline
Each AI pipeline invocation runs in a virtual thread (Java 17+ preview, Java 21+ stable). This allows the RTP receive loop to continue while the AI pipeline processes, preventing audio loss during processing.

## What's Not Included (MVP scope)

- **SRTP/TLS** — No encryption; add srtp4j for production
- **SIP Registration** — Server is receive-only; doesn't register with a SIP registrar
- **DTMF** — No RFC 2833 or SIP INFO DTMF handling
- **Multiple codecs** — Only PCMU; no G.729, Opus, etc.
- **Call transfer** — No REFER support
- **Clustering** — Single instance only
