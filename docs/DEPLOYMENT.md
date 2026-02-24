# Deployment Guide

## Local Development

```bash
mvn clean package
java -jar target/sip-ai-voice-agent-1.0.0-SNAPSHOT.jar
```

## Docker

```bash
cp .env.example .env
# Edit .env with your API keys
docker-compose up --build
```

**Important:** Use `network_mode: host` (default in docker-compose.yml) to avoid NAT issues with RTP. SIP/RTP don't work well behind Docker's default bridge networking.

## Cloud Deployment

### Requirements
- Public IP address (SIP/RTP need direct UDP connectivity)
- Ports open: 5060/udp (SIP), 20000-20100/udp (RTP)
- No symmetric NAT between server and SIP clients

### AWS EC2
```bash
# Security group: allow UDP 5060, UDP 20000-20100
# Use a t3.small or larger
# Set SIP_HOST to the instance's private IP
# Clients connect to the public IP
```

### Firewall Rules
```bash
# UFW example
sudo ufw allow 5060/udp
sudo ufw allow 20000:20100/udp
```

### Connecting a SIP Trunk
Point your SIP trunk provider (Twilio, Telnyx, VoIP.ms) to send INVITEs to your server's public IP:5060. The agent will answer automatically.

### systemd Service
```ini
[Unit]
Description=SIP AI Voice Agent
After=network.target

[Service]
Type=simple
User=sipai
WorkingDirectory=/opt/sip-ai-voice-agent
ExecStart=/usr/bin/java -jar sip-ai-voice-agent.jar
Restart=always
EnvironmentFile=/opt/sip-ai-voice-agent/.env

[Install]
WantedBy=multi-user.target
```
