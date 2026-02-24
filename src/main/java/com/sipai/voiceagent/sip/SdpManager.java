package com.sipai.voiceagent.sip;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sdp.*;
import java.util.Vector;

/**
 * Manages SDP offer/answer creation and parsing.
 */
public class SdpManager {
    private static final Logger log = LoggerFactory.getLogger(SdpManager.class);

    private final SdpFactory sdpFactory;

    public SdpManager() {
        this.sdpFactory = SdpFactory.getInstance();
    }

    /**
     * Create an SDP answer for an incoming INVITE.
     *
     * @param localIp  Our IP address
     * @param rtpPort  Our RTP port
     * @param offerSdp The incoming SDP offer (can be null for late offer)
     * @return SDP answer as string
     */
    public String createAnswer(String localIp, int rtpPort, String offerSdp) throws SdpException {
        SessionDescription sd = sdpFactory.createSessionDescription();

        // v=0
        sd.setVersion(sdpFactory.createVersion(0));

        // o=sipai 0 0 IN IP4 <localIp>
        Origin origin = sdpFactory.createOrigin("sipai", System.currentTimeMillis() / 1000,
                System.currentTimeMillis() / 1000, "IN", "IP4", localIp);
        sd.setOrigin(origin);

        // s=SIP AI Voice Agent
        sd.setSessionName(sdpFactory.createSessionName("SIP AI Voice Agent"));

        // c=IN IP4 <localIp>
        Connection conn = sdpFactory.createConnection("IN", "IP4", localIp);
        sd.setConnection(conn);

        // t=0 0
        Vector<TimeDescription> timeDescs = new Vector<>();
        TimeDescription td = sdpFactory.createTimeDescription();
        td.setTime(sdpFactory.createTime());
        timeDescs.add(td);
        sd.setTimeDescriptions(timeDescs);

        // m=audio <rtpPort> RTP/AVP 0
        // a=rtpmap:0 PCMU/8000
        // a=ptime:20
        // a=sendrecv
        Vector<MediaDescription> mediaDescs = new Vector<>();
        int[] formats = {0}; // PCMU
        MediaDescription md = sdpFactory.createMediaDescription("audio", rtpPort, 1, "RTP/AVP", formats);
        md.setAttribute("rtpmap", "0 PCMU/8000");
        md.setAttribute("ptime", "20");
        md.setAttribute("sendrecv", null);

        mediaDescs.add(md);
        sd.setMediaDescriptions(mediaDescs);

        String sdpString = sd.toString();
        log.debug("Created SDP answer:\n{}", sdpString);
        return sdpString;
    }

    /**
     * Parse the remote RTP address and port from an SDP offer.
     */
    public RtpEndpoint parseRemoteRtp(String sdpContent) {
        try {
            SessionDescription sd = sdpFactory.createSessionDescription(sdpContent);

            // Get connection address (could be at session level or media level)
            String address = null;
            Connection conn = sd.getConnection();
            if (conn != null) {
                address = conn.getAddress();
            }

            @SuppressWarnings("unchecked")
            Vector<MediaDescription> mediaDescs = sd.getMediaDescriptions(false);
            if (mediaDescs != null) {
                for (MediaDescription md : mediaDescs) {
                    if ("audio".equals(md.getMedia().getMediaType())) {
                        int port = md.getMedia().getMediaPort();

                        // Check for media-level connection
                        Connection mediaConn = md.getConnection();
                        if (mediaConn != null) {
                            address = mediaConn.getAddress();
                        }

                        if (address != null) {
                            log.info("Parsed remote RTP endpoint: {}:{}", address, port);
                            return new RtpEndpoint(address, port);
                        }
                    }
                }
            }
        } catch (SdpException e) {
            log.error("Failed to parse SDP", e);
        }
        return null;
    }

    /**
     * Represents a remote RTP endpoint (host and port).
     */
    public record RtpEndpoint(String host, int port) {}
}
