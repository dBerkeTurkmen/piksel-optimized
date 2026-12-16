package com.pikselblok.pikselagent.events;

import java.util.List;

/**
 * @param nextSequence pass as afterSequence on the next read: the last returned event when the read was cut off by
 *     the limit, otherwise the newest sequence at read time (so filtered-out events are not rescanned)
 * @param latestSequence newest sequence ever assigned, 0 if none yet
 * @param oldestSequence oldest sequence still kept, 0 if the log is empty; a reader whose afterSequence is below
 *     this minus one has missed events
 */
public record EventReadResult(List<LoggedEvent> events, long nextSequence, long latestSequence, long oldestSequence) {}
