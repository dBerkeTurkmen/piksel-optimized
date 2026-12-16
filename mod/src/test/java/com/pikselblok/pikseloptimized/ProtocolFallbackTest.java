package com.pikselblok.pikseloptimized;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProtocolFallbackTest {
    @Test
    void decodeErrorsCountInEveryPhase() {
        String chickenNetwork =
                "Internal Exception: io.netty.handler.codec.DecoderException: Received unknown packet id 25";
        assertTrue(ProtocolFallback.isProtocolFailure(chickenNetwork, false, true));
        assertTrue(ProtocolFallback.isProtocolFailure(chickenNetwork, false, false));
    }

    @Test
    void timeoutsCountOnlyBeforePlay() {
        assertTrue(ProtocolFallback.isProtocolFailure("Timed out", true, false));
        assertFalse(ProtocolFallback.isProtocolFailure("Timed out", true, true));
    }

    @Test
    void kicksAndResetsDoNotCount() {
        assertFalse(ProtocolFallback.isProtocolFailure(
                "Internal Exception: java.net.SocketException: Connection reset", false, true));
        assertFalse(ProtocolFallback.isProtocolFailure("You are banned from this server", false, false));
    }
}
