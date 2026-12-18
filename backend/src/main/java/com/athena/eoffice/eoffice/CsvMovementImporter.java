package com.athena.eoffice.eoffice;

import com.athena.eoffice.common.util.Digest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Parses an e-Office-style file-movement report (CSV) into {@link EOfficeEventDto}s.
 *
 * <p><b>The column layout is ASSUMED.</b> No real e-Office export was available while building this; the columns, action
 * vocabulary and timestamp formats below are a documented guess (see docs/EOFFICE_CSV_FORMAT.md) that must be checked
 * against a real report and adjusted (header aliases / action words / date formats are the intended extension points).
 */
@Component
public class CsvMovementImporter {

    public static final int MAX_ROWS = 100_000;

    public record RowError(int line, String message) { }
    public record ParseResult(int rowsRead, List<EOfficeEventDto> events, List<RowError> errors) { }

    /** header alias (lower-case, spaces/dashes -> underscore) -> canonical column */
    private static final Map<String, String> ALIASES = new HashMap<>();
    static {
        for (String a : List.of("file_no", "file_number", "fileno", "file_id", "file")) ALIASES.put(a, "file_no");
        for (String a : List.of("subject", "file_subject", "title")) ALIASES.put(a, "subject");
        for (String a : List.of("category", "file_category", "type", "file_type")) ALIASES.put(a, "category");
        for (String a : List.of("action", "movement_type", "movement", "activity")) ALIASES.put(a, "action");
        for (String a : List.of("officer_code", "employee_code", "employee_id", "from_officer", "action_by", "officer")) ALIASES.put(a, "officer_code");
        for (String a : List.of("target_officer_code", "to_officer", "forwarded_to", "target_employee_code", "to_officer_code")) ALIASES.put(a, "target_officer_code");
        for (String a : List.of("action_datetime", "action_date_time", "date_time", "datetime", "timestamp", "action_date")) ALIASES.put(a, "action_datetime");
        for (String a : List.of("movement_id", "id", "event_id", "transaction_id")) ALIASES.put(a, "movement_id");
    }

    private static final Map<String, EventType> ACTIONS = new HashMap<>();
    static {
        for (String a : List.of("received", "receive", "inward", "created", "file_received")) ACTIONS.put(a, EventType.FILE_RECEIVED);
        for (String a : List.of("noted", "note", "noting", "put_up", "file_noted")) ACTIONS.put(a, EventType.FILE_NOTED);
        for (String a : List.of("forwarded", "forward", "sent", "marked", "moved", "file_forwarded")) ACTIONS.put(a, EventType.FILE_FORWARDED);
        for (String a : List.of("disposed", "dispose", "disposal", "closed", "close", "file_disposed")) ACTIONS.put(a, EventType.FILE_DISPOSED);
    }

    private static final List<DateTimeFormatter> LOCAL_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss"), DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"), DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));

    private final ZoneId zone;

    public CsvMovementImporter(@Value("${app.eoffice.csv.timezone:Asia/Kolkata}") String zone) { this.zone = ZoneId.of(zone); }

    public ParseResult parse(String csv) {
        List<RowError> errors = new ArrayList<>();
        List<EOfficeEventDto> out = new ArrayList<>();
        List<Row> rows;
        try { rows = records(csv.startsWith("\uFEFF") ? csv.substring(1) : csv); }
        catch (IllegalArgumentException e) { return new ParseResult(0, out, List.of(new RowError(0, e.getMessage()))); }
        if (rows.isEmpty()) return new ParseResult(0, out, List.of(new RowError(1, "empty file: a header row is required")));

        Map<String, Integer> col = new HashMap<>();
        Row header = rows.get(0);
        for (int i = 0; i < header.cells.size(); i++) {
            String key = header.cells.get(i).trim().toLowerCase(Locale.ROOT).replaceAll("[\\s\\-]+", "_");
            String canon = ALIASES.get(key);
            if (canon != null && !col.containsKey(canon)) col.put(canon, i);
        }
        for (String req : List.of("file_no", "action", "officer_code", "action_datetime")) {
            if (!col.containsKey(req)) errors.add(new RowError(header.line, "missing required column '" + req + "' (accepted headers: " + aliasesOf(req) + ")"));
        }
        if (!errors.isEmpty()) return new ParseResult(0, out, errors);
        if (rows.size() - 1 > MAX_ROWS) return new ParseResult(0, out, List.of(new RowError(0, "more than " + MAX_ROWS + " rows; split the file")));

        int read = 0;
        for (Row r : rows.subList(1, rows.size())) {
            if (r.cells.stream().allMatch(c -> c.isBlank())) continue;
            read++;
            try {
                String file = req(r, col, "file_no");
                String actionRaw = req(r, col, "action");
                EventType type = ACTIONS.get(actionRaw.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s\\-]+", "_"));
                if (type == null) throw new IllegalArgumentException("unknown action '" + actionRaw + "' (expected one of: received, noted, forwarded, disposed or their synonyms)");
                String officer = req(r, col, "officer_code");
                String target = opt(r, col, "target_officer_code");
                if (type == EventType.FILE_FORWARDED && target == null) throw new IllegalArgumentException("forwarded rows need target_officer_code");
                if (type != EventType.FILE_FORWARDED) target = null;
                Instant at = parseTime(req(r, col, "action_datetime"));
                String id = opt(r, col, "movement_id");
                if (id == null) id = "csv-" + Digest.sha256(String.join("|", file, type.name(), officer, String.valueOf(target), String.valueOf(at.toEpochMilli()))).substring(0, 32);
                out.add(new EOfficeEventDto(id, type, file, officer, target, at, opt(r, col, "subject"), opt(r, col, "category")));
            } catch (IllegalArgumentException e) {
                errors.add(new RowError(r.line, e.getMessage()));
            }
        }
        return new ParseResult(read, out, errors);
    }

    Instant parseTime(String s) {
        String t = s.trim();
        try { return OffsetDateTime.parse(t).toInstant(); } catch (DateTimeParseException ignored) { }
        try { return LocalDateTime.parse(t).atZone(zone).toInstant(); } catch (DateTimeParseException ignored) { }
        for (DateTimeFormatter f : LOCAL_FORMATS) {
            try { return LocalDateTime.parse(t, f).atZone(zone).toInstant(); } catch (DateTimeParseException ignored) { }
        }
        throw new IllegalArgumentException("unrecognised date-time '" + s + "' (accepted: ISO-8601, yyyy-MM-dd HH:mm[:ss], dd-MM-yyyy HH:mm[:ss], dd/MM/yyyy HH:mm[:ss]; no offset = " + zone + ")");
    }

    private static String req(Row r, Map<String, Integer> col, String name) {
        String v = opt(r, col, name);
        if (v == null) throw new IllegalArgumentException("missing value for '" + name + "'");
        return v;
    }

    private static String opt(Row r, Map<String, Integer> col, String name) {
        Integer i = col.get(name);
        if (i == null || i >= r.cells.size()) return null;
        String v = r.cells.get(i).trim();
        return v.isEmpty() ? null : v;
    }

    private static String aliasesOf(String canon) {
        return ALIASES.entrySet().stream().filter(e -> e.getValue().equals(canon)).map(Map.Entry::getKey).sorted().toList().toString();
    }

    private record Row(int line, List<String> cells) { }

    /** Minimal RFC 4180 reader: commas, double-quoted fields with "" escapes and embedded newlines. */
    static List<Row> records(String text) {
        List<Row> rows = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean quoted = false, wasQuoted = false;
        int line = 1, startLine = 1;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { sb.append('"'); i++; }
                    else quoted = false;
                } else { if (c == '\n') line++; sb.append(c); }
            } else if (c == '"' && sb.length() == 0 && !wasQuoted) { quoted = true; wasQuoted = true; }
            else if (c == ',') { cells.add(sb.toString()); sb.setLength(0); wasQuoted = false; }
            else if (c == '\r') { /* handled with \n */ }
            else if (c == '\n') {
                cells.add(sb.toString()); sb.setLength(0); wasQuoted = false;
                rows.add(new Row(startLine, cells)); cells = new ArrayList<>(); line++; startLine = line;
            } else sb.append(c);
        }
        if (quoted) throw new IllegalArgumentException("unterminated quoted field starting before line " + line);
        if (sb.length() > 0 || !cells.isEmpty()) { cells.add(sb.toString()); rows.add(new Row(startLine, cells)); }
        return rows;
    }
}
