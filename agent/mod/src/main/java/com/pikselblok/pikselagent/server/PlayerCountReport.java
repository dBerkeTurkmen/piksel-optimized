package com.pikselblok.pikselagent.server;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Combines every place a server shows a player count and says which number is probably the sub-server or the network. */
final class PlayerCountReport {
    /** A screen text region to search: the sidebar, tab header and so on, one entry per line. */
    record TextSource(String source, List<String> lines) {}

    record SourceCount(
            String source, int online, @Nullable Integer maximum, String evidence, String interpretation) {}

    record Report(
            List<SourceCount> sources,
            @Nullable Integer subServerEstimate,
            @Nullable Integer networkEstimate,
            String note) {}

    static final String SOURCE_TAB_LIST = "tab_list";
    static final String SOURCE_STATUS_PING = "status_ping";

    private static final String PING_CAVEAT =
            " Proxies usually answer a server-list ping with the network-wide total, and may fake, cap or hide it.";

    private PlayerCountReport() {}

    /**
     * @param tabListSize listed players in the tab list; 0 when empty
     * @param statusPingOnline online count from a server-list ping, null when unknown
     * @param statusPingMaximum slot count from the same ping, null when unknown
     * @param statusPingIsFresh false when the ping result is cached or came from the server list screen
     */
    static Report build(
            int tabListSize,
            @Nullable Integer statusPingOnline,
            @Nullable Integer statusPingMaximum,
            boolean statusPingIsFresh,
            List<TextSource> textSources) {
        List<SourceCount> sources = new ArrayList<>();
        sources.add(new SourceCount(
                SOURCE_TAB_LIST,
                tabListSize,
                null,
                tabListSize + " listed players in the tab list",
                "Players listed in the tab list of the server you are connected to: normally this sub-server only, "
                        + "unless a proxy merges tab lists across the network. NPC and fake entries are counted too."));
        if (statusPingOnline != null) {
            String freshness = statusPingIsFresh ? "fresh ping" : "cached ping";
            sources.add(new SourceCount(
                    SOURCE_STATUS_PING,
                    statusPingOnline,
                    statusPingMaximum,
                    freshness + ": " + statusPingOnline + (statusPingMaximum == null ? "" : "/" + statusPingMaximum),
                    compare(statusPingOnline, tabListSize) + PING_CAVEAT));
        }
        for (TextSource textSource : textSources) {
            addParsedCounts(textSource, tabListSize, sources);
        }
        return new Report(
                sources,
                tabListSize > 0 ? tabListSize : null,
                networkEstimate(tabListSize, sources),
                "Estimates are heuristics: a count larger than the tab list is assumed network-wide. Verify with the "
                        + "individual sources before trusting a number.");
    }

    private static void addParsedCounts(TextSource textSource, int tabListSize, List<SourceCount> sources) {
        for (String line : textSource.lines()) {
            for (PlayerCountParser.ParsedCount parsed : PlayerCountParser.parse(line)) {
                String caution = parsed.labelled() ? "" : " Unlabelled n/m pair: may not be a player count at all.";
                sources.add(new SourceCount(
                        textSource.source(),
                        parsed.online(),
                        parsed.maximum(),
                        parsed.matchedText(),
                        compare(parsed.online(), tabListSize) + caution));
            }
        }
    }

    private static String compare(int count, int tabListSize) {
        if (tabListSize == 0) {
            return "The tab list is empty, so this cannot be compared with it.";
        }
        if (count == tabListSize) {
            return "Equals the tab list size: probably this sub-server.";
        }
        if (count > tabListSize) {
            return "Larger than the tab list (" + tabListSize + "): probably network-wide, or the tab list hides players.";
        }
        return "Smaller than the tab list (" + tabListSize
                + "): probably a subset such as one world, lobby or queue, or it excludes vanished players.";
    }

    private static @Nullable Integer networkEstimate(int tabListSize, List<SourceCount> sources) {
        Integer estimate = null;
        for (SourceCount source : sources) {
            boolean isTabList = source.source().equals(SOURCE_TAB_LIST);
            if (!isTabList && source.online() > tabListSize && (estimate == null || source.online() > estimate)) {
                estimate = source.online();
            }
        }
        return estimate;
    }
}
