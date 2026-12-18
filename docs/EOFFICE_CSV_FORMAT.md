# e-Office file-movement CSV import — ASSUMED format

> **This format is an assumption.** It was designed for this project from a general understanding of what an e-Office
> "file movement" report contains (file number, who did what, to whom, when). No real e-Office export was available, so
> **nothing here has been checked against a real report**. Expect to adjust the header aliases, action words and date
> formats in `CsvMovementImporter` once a genuine export is at hand; those three tables are the only places that need to change.

`POST /api/eoffice/import/csv` (ADMIN, `Content-Type: text/csv`, body = the file). Query flags: `dryRun=true` (parse and report,
store nothing), `strict=true` (store nothing if any row is invalid). Default: valid rows are imported, bad rows are reported
with their line numbers.

```bash
curl -X POST 'http://localhost:8080/api/eoffice/import/csv?dryRun=true' \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: text/csv' --data-binary @docs/samples/eoffice_movement_sample.csv
```

## Columns

A header row is required; header matching ignores case, spaces and dashes (`File No` = `file_no`). Column order is free;
unknown columns are ignored.

| Canonical column | Required | Accepted header names | Meaning |
|---|---|---|---|
| `file_no` | yes | file_no, file_number, fileno, file_id, file | File identifier; becomes the work item |
| `action` | yes | action, movement_type, movement, activity | What happened (vocabulary below) |
| `officer_code` | yes | officer_code, employee_code, employee_id, from_officer, action_by, officer | Employee code of the officer who acted; must equal `employeeId` of an Athena user to be linked |
| `action_datetime` | yes | action_datetime, action_date_time, date_time, datetime, timestamp, action_date | When it happened (valid time) |
| `target_officer_code` | for forwards | target_officer_code, to_officer, forwarded_to, target_employee_code, to_officer_code | Who the file was forwarded to |
| `subject` | no | subject, file_subject, title | Used by the linking rules; first non-empty value per file wins |
| `category` | no | category, file_category, type, file_type | Used by the linking rules / SLA |
| `movement_id` | no | movement_id, id, event_id, transaction_id | Stable id of the movement row, if the report has one |

## Action vocabulary (case-insensitive, spaces/dashes → underscore)

| Event | Words accepted |
|---|---|
| FILE_RECEIVED | received, receive, inward, created, file_received |
| FILE_NOTED | noted, note, noting, put_up, file_noted |
| FILE_FORWARDED | forwarded, forward, sent, marked, moved, file_forwarded |
| FILE_DISPOSED | disposed, dispose, disposal, closed, close, file_disposed |

An unknown word is a row error; it is never guessed.

## Timestamps

ISO-8601 with an offset or `Z` (`2026-06-04T15:30:00+05:30`), or without an offset: `yyyy-MM-dd HH:mm[:ss]`,
`dd-MM-yyyy HH:mm[:ss]`, `dd/MM/yyyy HH:mm[:ss]`. A timestamp without an offset is **assumed to be Asia/Kolkata** (configurable:
`app.eoffice.csv.timezone`). `01-02-2026` is read as 1 February (day first), never as January 2nd.

## Parsing and idempotency

* RFC 4180 subset: comma separator, `"` quoting with `""` escapes, embedded newlines inside quotes, LF or CRLF, optional UTF-8 BOM.
  Other delimiters (`;`, tab) are **not** supported.
* Idempotent: the event id is `movement_id` when present, otherwise a deterministic hash of
  `(file_no, action, officer_code, target_officer_code, instant)`. Importing the same report twice, or an overlapping report,
  inserts each movement once (same pipeline and duplicate handling as the mock feed and the push API).
* Limit: 100,000 data rows per request.
* After import, only the scores the new events can affect are recomputed (incremental rescoring).

## What is not handled

Multi-line headers, delimiters other than comma, Excel files, non-UTF-8 encodings, an action column that encodes direction in
free text, rows that carry several movements, and anything specific to a real deployment's report layout.
