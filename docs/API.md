# Configuration Reference

All settings are configured via environment variables or a `.env` file in the project root.

## SIP Settings

| Variable | Default | Description |
|----------|---------|-------------|
| `SIP_HOST` | `0.0.0.0` | IP address to bind the SIP stack |
| `SIP_PORT` | `5060` | SIP listening port |
| `SIP_TRANSPORT` | `udp` | Transport protocol (`udp` or `tcp`) |

## RTP Settings

| Variable | Default | Description |
|----------|---------|-------------|
| `RTP_PORT_MIN` | `20000` | Start of RTP port range (even numbers) |
| `RTP_PORT_MAX` | `20100` | End of RTP port range |

## AI Provider

| Variable | Default | Description |
|----------|---------|-------------|
| `AI_PROVIDER` | `openai` | LLM provider: `openai` or `groq` |
| `OPENAI_API_KEY` | — | OpenAI API key (required for STT, TTS; required for LLM if provider=openai) |
| `GROQ_API_KEY` | — | Groq API key (required if provider=groq) |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | OpenAI API base URL |
| `GROQ_BASE_URL` | `https://api.groq.com/openai/v1` | Groq API base URL |

## Model Settings

| Variable | Default | Description |
|----------|---------|-------------|
| `LLM_MODEL` | `gpt-4o` (openai) / `llama-3.3-70b-versatile` (groq) | Chat completion model |
| `TTS_MODEL` | `tts-1` | OpenAI TTS model (`tts-1` or `tts-1-hd`) |
| `TTS_VOICE` | `alloy` | TTS voice: `alloy`, `echo`, `fable`, `onyx`, `nova`, `shimmer` |
| `WHISPER_MODEL` | `whisper-1` | Whisper STT model |

## Behavior

| Variable | Default | Description |
|----------|---------|-------------|
| `SYSTEM_PROMPT` | *(conversational assistant)* | System prompt for the LLM |
| `SILENCE_THRESHOLD_MS` | `1500` | Silence duration before processing speech |
| `MAX_RECORDING_MS` | `30000` | Maximum single utterance recording length |
