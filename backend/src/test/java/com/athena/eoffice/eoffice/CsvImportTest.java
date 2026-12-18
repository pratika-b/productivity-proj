package com.athena.eoffice.eoffice;

import com.athena.eoffice.support.ScoringFixture;
import com.athena.eoffice.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CsvImportTest extends ScoringFixture {
    @Autowired CsvMovementImporter importer;
    @Autowired EventRepo eventRepo;
    @Autowired WorkItemRepo workItemRepo;

    @BeforeEach void setUp() { baseSetup(); }

    private String sample() throws Exception {
        return new String(new ClassPathResource("eoffice_movement_sample.csv").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void parsesTheDocumentedSampleIncludingQuotedCommasAndMixedDateFormats() throws Exception {
        var r = importer.parse(sample());
        assertEquals(0, r.errors().size(), r.errors().toString());
        assertEquals(6, r.rowsRead());
        assertEquals(6, r.events().size());
        var first = r.events().get(0);
        assertEquals("Procurement of laptops, phase 2", first.subject());
        assertEquals(EventType.FILE_RECEIVED, first.type());
        assertEquals(Instant.parse("2026-06-02T04:30:00Z"), first.occurredAt(), "02-06-2026 10:00 IST (assumed zone) = 04:30Z, day-first");
        assertEquals("MV-9001", r.events().get(3).eventId());
        assertTrue(r.events().get(0).eventId().startsWith("csv-"));
        assertEquals(EventType.FILE_RECEIVED, r.events().get(4).type(), "'Inward' is a synonym of received");
        assertEquals(Instant.parse("2026-06-04T10:00:00Z"), r.events().get(5).occurredAt(), "explicit +05:30 offset honoured");
        assertEquals("CSV-A", r.events().get(2).employeeCode());
        assertEquals("CSV-B", r.events().get(2).targetEmployeeCode());
    }

    @Test
    void reportsRowErrorsWithLineNumbersAndRequiresTheCoreColumns() {
        String bad = "file_no,action,officer_code,action_datetime,target_officer_code\n"
                + "F1,received,A,2026-06-01 10:00,\n"
                + "F2,teleported,A,2026-06-01 10:00,\n"
                + "F3,forwarded,A,2026-06-01 10:00,\n"
                + "F4,received,A,not-a-date,\n"
                + "F5,received,,2026-06-01 10:00,\n";
        var r = importer.parse(bad);
        assertEquals(1, r.events().size());
        assertEquals(List.of(3, 4, 5, 6), r.errors().stream().map(CsvMovementImporter.RowError::line).toList());
        assertTrue(r.errors().get(0).message().contains("unknown action"));
        assertTrue(r.errors().get(1).message().contains("target_officer_code"));
        assertTrue(r.errors().get(2).message().contains("date-time"));
        var noCols = importer.parse("file_no,subject\nF1,x\n");
        assertTrue(noCols.errors().stream().anyMatch(e -> e.message().contains("'action'")));
        assertTrue(importer.parse("").errors().size() == 1);
    }

    @Test
    void handlesBomCrlfEmbeddedNewlinesAndEscapedQuotes() {
        String csv = "\uFEFFfile_no,subject,action,officer_code,action_datetime\r\n"
                + "F1,\"line one\nline \"\"two\"\"\",received,A,2026-06-01T10:00:00Z\r\n";
        var r = importer.parse(csv);
        assertEquals(0, r.errors().size(), r.errors().toString());
        assertEquals("line one\nline \"two\"", r.events().get(0).subject());
    }

    @Test
    void endpointImportsIdempotentlyLinksEmployeesAndSupportsDryRunAndStrict() throws Exception {
        User a = employee(), b = employee();
        String csv = sample().replace("CSV-A", a.getEmployeeId()).replace("CSV-B", b.getEmployeeId()).replace("CSV-00", "CSVX-" + next() + "-");
        JsonNode dry = data(mvc.perform(post("/eoffice/import/csv?dryRun=true").header("Authorization", token(admin))
                .contentType("text/csv").content(csv)).andExpect(status().isOk()).andReturn());
        assertEquals(6, dry.get("eventsParsed").asInt());
        assertFalse(dry.get("imported").asBoolean());
        assertTrue(dry.get("formatAssumed").asBoolean());

        JsonNode first = data(mvc.perform(post("/eoffice/import/csv").header("Authorization", token(admin)).contentType("text/csv").content(csv))
                .andExpect(status().isOk()).andReturn());
        assertEquals(6, first.get("ingest").get("accepted").asInt());
        JsonNode again = data(mvc.perform(post("/eoffice/import/csv").header("Authorization", token(admin)).contentType("text/csv").content(csv))
                .andExpect(status().isOk()).andReturn());
        assertEquals(0, again.get("ingest").get("accepted").asInt());
        assertEquals(6, again.get("ingest").get("duplicates").asInt());

        // forwarded file CSVX-..1 : A held ~23h, B held ~79h before disposal -> replay shows both holders
        var item = workItemRepo.findByFileNumberIn(java.util.Set.of(csv.split("\n")[1].split(",")[0].replace("\"", ""))).get(0);
        var evs = eventRepo.findByWorkItemIdOrderByOccurredAtAscIdAsc(item.getId());
        var m = com.athena.eoffice.eoffice.replay.MovementReplay.replay(evs.stream().map(com.athena.eoffice.productivity.ScoreService::toEv).toList());
        assertEquals(2, m.segments().size());
        assertEquals(a.getId(), m.segments().get(0).employeeId());
        assertEquals(b.getId(), m.segments().get(1).employeeId());

        JsonNode strict = data(mvc.perform(post("/eoffice/import/csv?strict=true").header("Authorization", token(admin)).contentType(MediaType.parseMediaType("text/csv"))
                .content("file_no,action,officer_code,action_datetime\nS1,received," + a.getEmployeeId() + ",2026-06-01 10:00\nS2,bogus," + a.getEmployeeId() + ",2026-06-01 10:00\n"))
                .andExpect(status().isOk()).andReturn());
        assertFalse(strict.get("imported").asBoolean());
        assertEquals(1, strict.get("rowErrorCount").asInt());
        mvc.perform(post("/eoffice/import/csv").header("Authorization", token(employee())).contentType("text/csv").content(csv)).andExpect(status().isForbidden());
    }

    /** Regression: these list endpoints were once removed by accident during a refactor and nothing noticed. */
    @Test
    void listAndMovementEndpointsExistAndEnforceAccess() throws Exception {
        User a = employee(), b = employee();
        file(a, Instant.parse("2026-06-02T08:00:00Z"), 24, true);
        mvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/eoffice/events?employeeId=" + a.getId()), a)).andExpect(status().isOk());
        JsonNode items = data(mvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/eoffice/work-items?assigneeId=" + a.getId()), a))
                .andExpect(status().isOk()).andReturn());
        assertEquals(1, items.size());
        mvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/eoffice/work-items?assigneeId=" + a.getId()), b)).andExpect(status().isForbidden());
        long id = items.get(0).get("id").asLong();
        JsonNode mv = data(mvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/eoffice/work-items/" + id + "/movement"), a))
                .andExpect(status().isOk()).andReturn());
        assertEquals(1, mv.get("segments").size());
        mvc.perform(authed(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/eoffice/work-items/" + id + "/movement"), b)).andExpect(status().isForbidden());
    }
}
