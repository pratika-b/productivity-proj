package com.athena.eoffice.eoffice;

import java.time.Instant;
import java.util.List;

/**
 * Boundary to the government e-Office system. The MVP ships {@link MockEOfficeAdapter}; a production
 * {@code ApiEOfficeAdapter} would implement the same contract (NOT implemented in this repository).
 * Adapters may redeliver events — the ingestion service is idempotent on {@code eventId}.
 */
public interface EOfficeAdapter {
    String name();

    /** Events with {@code occurredAt} strictly after {@code since} (or all when null), oldest first. */
    List<EOfficeEventDto> fetchEvents(Instant since, int limit);
}
