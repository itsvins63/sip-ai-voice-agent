package com.sipai.voiceagent.sip;

import com.sipai.voiceagent.ai.AiPipeline;
import com.sipai.voiceagent.config.AppConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sip.*;
import javax.sip.address.AddressFactory;
import javax.sip.header.HeaderFactory;
import javax.sip.message.MessageFactory;
import javax.sip.message.Request;
import java.util.Properties;
import java.util.TooManyListenersException;

/**
 * JAIN-SIP stack setup and SIP event listener.
 */
public class SipServer implements SipListener {
    private static final Logger log = LoggerFactory.getLogger(SipServer.class);

    private final AppConfig config;
    private final AiPipeline aiPipeline;

    private SipFactory sipFactory;
    private SipStack sipStack;
    private SipProvider sipProvider;
    private MessageFactory messageFactory;
    private HeaderFactory headerFactory;
    private AddressFactory addressFactory;
    private SipCallHandler callHandler;

    public SipServer(AppConfig config, AiPipeline aiPipeline) {
        this.config = config;
        this.aiPipeline = aiPipeline;
    }

    public void start() throws Exception {
        sipFactory = SipFactory.getInstance();
        sipFactory.setPathName("gov.nist");

        Properties properties = new Properties();
        properties.setProperty("javax.sip.STACK_NAME", "SipAiVoiceAgent");
        properties.setProperty("javax.sip.IP_ADDRESS", config.getSipHost());
        properties.setProperty("gov.nist.javax.sip.TRACE_LEVEL", "32");
        properties.setProperty("gov.nist.javax.sip.DEBUG_LOG", "sip-debug.log");
        properties.setProperty("gov.nist.javax.sip.SERVER_LOG", "sip-server.log");
        properties.setProperty("gov.nist.javax.sip.LOG_MESSAGE_CONTENT", "true");
        properties.setProperty("gov.nist.javax.sip.LOG_FACTORY", "gov.nist.javax.sip.stack.LogRecordFactory");

        // Create SIP stack
        sipStack = sipFactory.createSipStack(properties);
        log.info("SIP stack created");

        // Create factories
        messageFactory = sipFactory.createMessageFactory();
        headerFactory = sipFactory.createHeaderFactory();
        addressFactory = sipFactory.createAddressFactory();

        // Create listening point
        ListeningPoint lp = sipStack.createListeningPoint(
                config.getSipHost(), config.getSipPort(), config.getSipTransport());
        log.info("Listening on {}:{}/{}", config.getSipHost(), config.getSipPort(), config.getSipTransport());

        // Create SIP provider
        sipProvider = sipStack.createSipProvider(lp);
        sipProvider.addSipListener(this);

        // Create SDP manager
        SdpManager sdpManager = new SdpManager();

        // Create call handler
        callHandler = new SipCallHandler(config, sdpManager, aiPipeline,
                messageFactory, headerFactory, addressFactory, sipProvider);

        log.info("SIP server started on {}:{}/{}", config.getSipHost(), config.getSipPort(), config.getSipTransport());
    }

    public void stop() {
        if (callHandler != null) {
            callHandler.shutdown();
        }
        if (sipStack != null) {
            sipStack.stop();
        }
        log.info("SIP server stopped");
    }

    @Override
    public void processRequest(RequestEvent event) {
        Request request = event.getRequest();
        String method = request.getMethod();

        log.debug("Received SIP request: {}", method);

        switch (method) {
            case Request.INVITE -> callHandler.handleInvite(event);
            case Request.ACK -> callHandler.handleAck(event);
            case Request.BYE -> callHandler.handleBye(event);
            case Request.CANCEL -> callHandler.handleCancel(event);
            default -> log.warn("Unhandled SIP method: {}", method);
        }
    }

    @Override
    public void processResponse(ResponseEvent event) {
        log.debug("Received SIP response: {}", event.getResponse().getStatusCode());
    }

    @Override
    public void processTimeout(TimeoutEvent event) {
        log.warn("SIP transaction timeout");
    }

    @Override
    public void processIOException(IOExceptionEvent event) {
        log.error("SIP IO exception: host={}, port={}", event.getHost(), event.getPort());
    }

    @Override
    public void processTransactionTerminated(TransactionTerminatedEvent event) {
        log.debug("SIP transaction terminated");
    }

    @Override
    public void processDialogTerminated(DialogTerminatedEvent event) {
        log.debug("SIP dialog terminated");
    }

    public int getActiveCallCount() {
        return callHandler != null ? callHandler.getActiveCallCount() : 0;
    }
}
