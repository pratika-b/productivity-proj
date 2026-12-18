package com.athena.eoffice.eoffice;

import java.time.Instant;

/**
 * Normalised e-Office movement event. {@code eventId} is the source system's unique id and the idempotency key.
 * {@code targetEmployeeCode} is only meaningful for {@link EventType#FILE_FORWARDED}.
 */
public record EOfficeEventDto(String eventId, EventType type, String fileNumber, String employeeCode,
                              String targetEmployeeCode, Instant occurredAt, String subject, String category) { }
