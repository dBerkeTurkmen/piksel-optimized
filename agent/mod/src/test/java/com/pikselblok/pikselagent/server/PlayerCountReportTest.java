package com.pikselblok.pikselagent.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerCountReportTest {
    @Test
    void pingLargerThanTabListIsNetworkWide() {
        PlayerCountReport.Report report = PlayerCountReport.build(
                40,
                1200,
                5000,
                true,
                List.of(new PlayerCountReport.TextSource("sidebar", List.of("Oyuncu: 40"))));
        assertEquals(40, report.subServerEstimate());
        assertEquals(1200, report.networkEstimate());
        assertEquals(3, report.sources().size());
        assertTrue(report.sources().get(1).interpretation().contains("network-wide"));
        assertTrue(report.sources().get(2).interpretation().contains("this sub-server"));
    }

    @Test
    void emptyTabListGivesNoSubServerEstimate() {
        PlayerCountReport.Report report = PlayerCountReport.build(0, null, null, false, List.of());
        assertNull(report.subServerEstimate());
        assertNull(report.networkEstimate());
        assertEquals(1, report.sources().size());
    }

    @Test
    void smallerThanTabListIsASubset() {
        PlayerCountReport.Report report = PlayerCountReport.build(
                50, null, null, false, List.of(new PlayerCountReport.TextSource("tab_footer", List.of("Online: 12"))));
        assertTrue(report.sources().get(1).interpretation().contains("subset"));
        assertNull(report.networkEstimate());
    }
}
