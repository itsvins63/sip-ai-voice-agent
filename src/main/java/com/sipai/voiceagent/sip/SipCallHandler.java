package com.sipai.voiceagent.sip;

import com.sipai.voiceagent.ai.AiPipeline;
import com.sipai.voiceagent.config.AppConfig;
import com.sipai.voiceagent.media.MediaSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sip.*;
import javax.sip.address.AddressFactory;
import javax.sip.header.*;
import javax.sip.message.MessageFactory;
import javax.sip.message.Request;
import javax.sip.message.Response;
import java.text.ParseException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Handles SIP call signaling: INVITE, ACK, BYE, CANCEL.
 */
public class SipCallHandler {
    private static final Logger log = LoggerFactory.getLogger(SipCallHandler.class);

    private final AppConfig config;
    private final SdpManager sdpManager;
    private final AiPipeline aiPipeline;
    private final MessageFactory messageFactory;
    private final HeaderFactory headerFactory;
    private final AddressFactory addressFactory;
    private final SipProvider sipProvider;

    private final ConcurrentHashMap<String, MediaSession> activeSessions = new ConcurrentHashMap<>();
    private final AtomicInteger rtpPortCounter;

    public SipCallHandler(AppConfig config, SdpManager sdpManager, AiPipeline aiPipeline,
                          MessageFactory messageFactory, HeaderFactory headerFactory,
                          AddressFactory addressFactory, SipProvider sipProvider) {
        this.config = config;
        this.sdpManager = sdpManager;
        this.aiPipeline = aiPipeline;
        this.messageFactory = messageFactory;
        this.headerFactory = headerFactory;
        this.addressFactory = addressFactory;
        this.sipProvider = sipProvider;
        this.rtpPortCounter = new AtomicInteger(config.getRtpPortMin());
    }

    public void handleInvite(RequestEvent event) {
        try {
            Request request = event.getRequest();
            ServerTransaction st = event.getServerTransaction();

            if (st == null) {
                st = sipProvider.getNewServerTransaction(request);
            }

            String callId = ((CallIdHeader) request.getHeader(CallIdHeader.NAME)).getCallId();
            log.info("[{}] Received INVITE", callId);

            // Send 100 Trying
            Response trying = messageFactory.createResponse(Response.TRYING, request);
            st.sendResponse(trying);
            log.debug("[{}] Sent 100 Trying", callId);

            // Send 180 Ringing
            Response ringing = messageFactory.createResponse(Response.RINGING, request);
            addRequiredHeaders(ringing, request);
            st.sendResponse(ringing);
            log.debug("[{}] Sent 180 Ringing", callId);

            // Parse remote SDP
            byte[] rawContent = request.getRawContent();
            String remoteSdp = rawContent != null ? new String(rawContent) : null;
            SdpManager.RtpEndpoint remoteRtp = null;
            if (remoteSdp != null) {
                remoteRtp = sdpManager.parseRemoteRtp(remoteSdp);
            }

            // Allocate RTP port
            int localRtpPort = allocateRtpPort();

            // Determine local IP
            String localIp = config.getSipHost();
            if ("0.0.0.0".equals(localIp)) {
                ViaHeader via = (ViaHeader) request.getHeader(ViaHeader.NAME);
                localIp = via.getReceived() != null ? sipProvider.getListeningPoint(config.getSipTransport()).getIPAddress() : 
                           sipProvider.getListeningPoint(config.getSipTransport()).getIPAddress();
            }

            // Create SDP answer
            String answerSdp = sdpManager.createAnswer(localIp, localRtpPort, remoteSdp);

            // Create and start media session
            String remoteHost = remoteRtp != null ? remoteRtp.host() : "0.0.0.0";
            int remotePort = remoteRtp != null ? remoteRtp.port() : 0;

            MediaSession mediaSession = new MediaSession(callId, localRtpPort, remoteHost, remotePort,
                    aiPipeline, config);
            activeSessions.put(callId, mediaSession);
            mediaSession.start();

            // Send 200 OK with SDP
            Response ok = messageFactory.createResponse(Response.OK, request);
            addRequiredHeaders(ok, request);

            ContentTypeHeader contentType = headerFactory.createContentTypeHeader("application", "sdp");
            ok.setContent(answerSdp, contentType);

            // Add Contact header
            ContactHeader contact = headerFactory.createContactHeader(
                    addressFactory.createAddress("sip:sipai@" + localIp + ":" + config.getSipPort()));
            ok.addHeader(contact);

            st.sendResponse(ok);
            log.info("[{}] Sent 200 OK with SDP (RTP port {})", callId, localRtpPort);

        } catch (Exception e) {
            log.error("Error handling INVITE", e);
            sendErrorResponse(event, Response.SERVER_INTERNAL_ERROR);
        }
    }

    public void handleAck(RequestEvent event) {
        String callId = ((CallIdHeader) event.getRequest().getHeader(CallIdHeader.NAME)).getCallId();
        log.info("[{}] Received ACK, call established", callId);
    }

    public void handleBye(RequestEvent event) {
        try {
            Request request = event.getRequest();
            String callId = ((CallIdHeader) request.getHeader(CallIdHeader.NAME)).getCallId();
            log.info("[{}] Received BYE", callId);

            // Stop media session
            MediaSession session = activeSessions.remove(callId);
            if (session != null) {
                session.stop();
            }

            // Send 200 OK
            ServerTransaction st = event.getServerTransaction();
            if (st == null) {
                st = sipProvider.getNewServerTransaction(request);
            }
            Response ok = messageFactory.createResponse(Response.OK, request);
            st.sendResponse(ok);
            log.info("[{}] Call terminated", callId);

        } catch (Exception e) {
            log.error("Error handling BYE", e);
        }
    }

    public void handleCancel(RequestEvent event) {
        try {
            Request request = event.getRequest();
            String callId = ((CallIdHeader) request.getHeader(CallIdHeader.NAME)).getCallId();
            log.info("[{}] Received CANCEL", callId);

            // Stop media session
            MediaSession session = activeSessions.remove(callId);
            if (session != null) {
                session.stop();
            }

            // Send 200 OK for CANCEL
            ServerTransaction st = event.getServerTransaction();
            if (st == null) {
                st = sipProvider.getNewServerTransaction(request);
            }
            Response ok = messageFactory.createResponse(Response.OK, request);
            st.sendResponse(ok);

        } catch (Exception e) {
            log.error("Error handling CANCEL", e);
        }
    }

    private void addRequiredHeaders(Response response, Request request) throws ParseException {
        // Copy To header and add tag
        ToHeader toHeader = (ToHeader) response.getHeader(ToHeader.NAME);
        if (toHeader.getTag() == null) {
            toHeader.setTag(String.valueOf(System.currentTimeMillis()));
        }
    }

    private int allocateRtpPort() {
        int port = rtpPortCounter.getAndAdd(2); // RTP uses even ports, RTCP uses odd
        if (port > config.getRtpPortMax()) {
            rtpPortCounter.set(config.getRtpPortMin());
            port = rtpPortCounter.getAndAdd(2);
        }
        return port;
    }

    private void sendErrorResponse(RequestEvent event, int statusCode) {
        try {
            ServerTransaction st = event.getServerTransaction();
            if (st == null) {
                st = sipProvider.getNewServerTransaction(event.getRequest());
            }
            Response response = messageFactory.createResponse(statusCode, event.getRequest());
            st.sendResponse(response);
        } catch (Exception e) {
            log.error("Failed to send error response", e);
        }
    }

    public void shutdown() {
        activeSessions.forEach((callId, session) -> {
            log.info("[{}] Shutting down media session", callId);
            session.stop();
        });
        activeSessions.clear();
    }

    public int getActiveCallCount() {
        return activeSessions.size();
    }
}
