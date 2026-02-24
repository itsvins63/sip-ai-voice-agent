# SIP AI Voice Agent

A SIP-based AI voice agent that accepts inbound phone calls via JAIN-SIP, processes speech through an AI pipeline (OpenAI Whisper → GPT-4/Groq → OpenAI TTS), and streams responses back to the caller as RTP audio.

## Architecture

```
┌─────────────┐     SIP/SDP      ┌──────────────────────────────┐
│  SIP Phone  │◄────────────────►│     SIP AI Voice Agent       │
│  / Softphone│     RTP/PCMU     │                              │
│             │◄────────────────►│  SipServer ← JAIN-SIP        │
└─────────────┘                  │  RtpHandler ← DatagramSocket │
                                 │  AiPipeline:                 │
                                 │    Whisper (STT)             │
                                 │    GPT-4/Groq (LLM)         │
                                 │    OpenAI TTS                │
                                 └──────────────────────────────┘
```

## Quick Start

### Prerequisites
- Java 17+
- Maven 3.8+
- OpenAI API key (for Whisper STT, GPT-4, and TTS)
- Optional: Groq API key (for faster LLM inference)

### Setup

```bash
# Clone and build
cd sip-ai-voice-agent
cp .env.example .env
# Edit .env with your API keys

# Build
mvn clean package

# Run
java -jar target/sip-ai-voice-agent-1.0.0-SNAPSHOT.jar
```

### Docker

```bash
cp .env.example .env
# Edit .env with your API keys
docker-compose up --build
```

### Test with a SIP client

Use any SIP softphone (Location, MicroSIP, Opal) pointed at your server's IP on port 5060.

```
SIP URI: sip:agent@<your-server-ip>:5060
```

## Configuration

All configuration via environment variables or `.env` file. See [docs/API.md](docs/API.md) for full reference.

| Variable | Default | Description |
|----------|---------|-------------|
| `SIP_HOST` | `0.0.0.0` | SIP listen address |
| `SIP_PORT` | `5060` | SIP listen port |
| `AI_PROVIDER` | `openai` | `openai` or `groq` |
| `OPENAI_API_KEY` | — | Required for STT/TTS (and LLM if provider=openai) |
| `LLM_MODEL` | `gpt-4o` | Chat model |

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Design Decisions](docs/DESIGN.md)
- [Configuration Reference](docs/API.md)
- [Call Flow](docs/CALL-FLOW.md)
- [Deployment Guide](docs/DEPLOYMENT.md)

## License

MIT — see [LICENSE](LICENSE).
