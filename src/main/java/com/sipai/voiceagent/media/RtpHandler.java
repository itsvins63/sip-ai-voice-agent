package com.sipai.voiceagent.media;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Handles RTP send/receive using plain DatagramSocket.
 * Implements minimal RTP (RFC 3550) with PCMU payload type 0.
 */
public class RtpHandler {
    private static final Logger log = LoggerFactory.getLogger(RtpHandler.class);

    private static final int RTP_HEADER_SIZE = 12;
    private static final int PCMU_PAYLOAD_TYPE = 0;
    private static final int MAX_PACKET_SIZE = 1500;

    private final int localPort;
    private volatile String remoteHost;
    private volatile int remotePort;
    private final Consumer<byte[]> audioCallback;

    private DatagramSocket socket;
    private Thread receiveThread;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private int sendSequence = 0;
    private int sendTimestamp = 0;
    private final int ssrc = (int) (Math.random() * Integer.MAX_VALUE);

    public RtpHandler(int localPort, String remoteHost, int remotePort, Consumer<byte[]> audioCallback) {
        this.localPort = localPort;
        this.remoteHost = remoteHost;
        this.remotePort = remotePort;
        this.audioCallback = audioCallback;
    }

    public void start() {
        try {
            socket = new DatagramSocket(localPort);
            socket.setSoTimeout(100); // 100ms timeout for clean shutdown
            running.set(true);

            receiveThread = new Thread(this::receiveLoop, "rtp-recv-" + localPort);
            receiveThread.setDaemon(true);
            receiveThread.start();

            log.info("RTP handler started on port {}", localPort);
        } catch (SocketException e) {
            log.error("Failed to start RTP handler on port {}", localPort, e);
            throw new RuntimeException("Failed to bind RTP socket", e);
        }
    }

    public void stop() {
        running.set(false);
        if (receiveThread != null) {
            receiveThread.interrupt();
        }
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
        log.info("RTP handler stopped on port {}", localPort);
    }

    private void receiveLoop() {
        byte[] buffer = new byte[MAX_PACKET_SIZE];

        while (running.get()) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);

                if (packet.getLength() <= RTP_HEADER_SIZE) continue;

                // Parse RTP header
                byte[] data = packet.getData();
                int offset = packet.getOffset();

                int version = (data[offset] >> 6) & 0x03;
                if (version != 2) continue; // Only RTP v2

                boolean padding = ((data[offset] >> 5) & 0x01) == 1;
                boolean extension = ((data[offset] >> 4) & 0x01) == 1;
                int csrcCount = data[offset] & 0x0F;
                int payloadType = data[offset + 1] & 0x7F;

                // We only handle PCMU (payload type 0)
                if (payloadType != PCMU_PAYLOAD_TYPE) continue;

                int headerSize = RTP_HEADER_SIZE + (csrcCount * 4);
                if (extension) {
                    // Skip extension header
                    int extOffset = headerSize;
                    if (extOffset + 4 <= packet.getLength()) {
                        int extLength = ((data[offset + extOffset + 2] & 0xFF) << 8)
                                | (data[offset + extOffset + 3] & 0xFF);
                        headerSize += 4 + (extLength * 4);
                    }
                }

                int payloadLength = packet.getLength() - headerSize;
                if (payloadLength <= 0) continue;

                byte[] payload = new byte[payloadLength];
                System.arraycopy(data, offset + headerSize, payload, 0, payloadLength);

                // Update remote address from incoming packet if not set
                if (remoteHost == null || remoteHost.equals("0.0.0.0")) {
                    remoteHost = packet.getAddress().getHostAddress();
                    remotePort = packet.getPort();
                    log.info("Learned remote RTP address: {}:{}", remoteHost, remotePort);
                }

                audioCallback.accept(payload);

            } catch (SocketTimeoutException e) {
                // Normal timeout, continue
            } catch (IOException e) {
                if (running.get()) {
                    log.error("Error receiving RTP packet", e);
                }
            }
        }
    }

    /**
     * Send an RTP packet with the given μ-law payload.
     */
    public void sendPacket(byte[] payload, int seqOverride, int tsOverride) {
        if (socket == null || socket.isClosed() || remoteHost == null) return;

        byte[] packet = new byte[RTP_HEADER_SIZE + payload.length];

        // RTP header
        packet[0] = (byte) 0x80; // V=2, no padding, no extension, CC=0
        packet[1] = (byte) PCMU_PAYLOAD_TYPE; // PT=0 (PCMU), no marker

        // Sequence number
        int seq = (seqOverride >= 0) ? seqOverride : sendSequence++;
        packet[2] = (byte) ((seq >> 8) & 0xFF);
        packet[3] = (byte) (seq & 0xFF);

        // Timestamp
        int ts = (tsOverride >= 0) ? tsOverride : sendTimestamp;
        sendTimestamp += payload.length;
        packet[4] = (byte) ((ts >> 24) & 0xFF);
        packet[5] = (byte) ((ts >> 16) & 0xFF);
        packet[6] = (byte) ((ts >> 8) & 0xFF);
        packet[7] = (byte) (ts & 0xFF);

        // SSRC
        packet[8] = (byte) ((ssrc >> 24) & 0xFF);
        packet[9] = (byte) ((ssrc >> 16) & 0xFF);
        packet[10] = (byte) ((ssrc >> 8) & 0xFF);
        packet[11] = (byte) (ssrc & 0xFF);

        // Payload
        System.arraycopy(payload, 0, packet, RTP_HEADER_SIZE, payload.length);

        try {
            InetAddress addr = InetAddress.getByName(remoteHost);
            DatagramPacket dgram = new DatagramPacket(packet, packet.length, addr, remotePort);
            socket.send(dgram);
        } catch (IOException e) {
            log.error("Error sending RTP packet to {}:{}", remoteHost, remotePort, e);
        }
    }

    public void setRemoteAddress(String host, int port) {
        this.remoteHost = host;
        this.remotePort = port;
        log.info("RTP remote updated to {}:{}", host, port);
    }

    public int getLocalPort() {
        return localPort;
    }
}
