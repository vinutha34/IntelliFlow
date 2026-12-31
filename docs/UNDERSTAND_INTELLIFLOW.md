# Understand IntelliFlow — in simple words

For Vinutha: read this before interviews or demos. Everything here matches
the actual code in this repo. If a line here ever disagrees with the code,
trust the code and fix this file.

## 1. What does IntelliFlow do? (30-second answer)

> "IntelliFlow is a data pipeline platform. Companies collect data from
> many APIs — events, weather, orders, catalogue data. IntelliFlow lets you create a
> pipeline for an API URL, fetches the data in Java, cleans it, removes
> duplicates, stores it in a database, shows data-quality scores and
> execution history, and has an AI assistant (Gemini) you can ask in
> plain English to create pipelines, run them, or explain failures."

Real-world example: a team ingests USGS earthquake events or hourly
weather data. Instead of a manual script, they create one pipeline in
IntelliFlow, schedule it, and check the dashboard for how many records
came in and whether the data was clean. The built-in presets use real
public sources (USGS earthquakes, Open-Meteo Bengaluru weather, GitHub
Spring repositories, Open Library books) — not fake/toy data.

## 2. Architecture — how a request flows

```
React frontend (port 3000)
   |  REST calls with JWT in "Authorization: Bearer ..." header
   v
Spring Boot backend (port 8080)
   Controller  -> receives the HTTP request, nothing more
   Service     -> business logic (pipelines, auth, AI, dashboard)
   ProcessingEngine -> fetches external API, cleans, dedupes, scores
   Repository  -> Spring Data JPA interfaces (database queries)
   v
Database: MySQL (real use) or H2 in-memory (quick local demo)
External: the pipeline's API URL + Google Gemini (backend only)
```

Key idea: the frontend never talks to the database or to Gemini
directly. Everything goes through the backend, so secrets (Gemini key,
DB password) stay on the server.

## 3. Each module, simply

| Module | What it does | Main files |
|---|---|---|
| Login / Register | BCrypt-hashed passwords; login returns a JWT valid 24h; every other API needs that token | `service/AuthService.java`, `security/JwtService.java`, `security/JwtAuthenticationFilter.java`, `pages/Login.js` |
| Data Pipelines | Create/edit/delete API pipelines, run manually; or upload a CSV file (`docs/sample-data.csv` sample) — parsed in Java, then the same validation/dedupe/quality/storage as API data. API = live/repeated data, CSV upload = your own one-time file | `service/PipelineService.java`, `pages/Pipelines.js` |
| Processing Engine | The heart: fetch API → validate → count missing fields → remove duplicates → store → save execution + quality result | `service/ProcessingEngine.java` |
| Dashboard | Counts from the database: records, pipelines, success/failed runs, average quality, recent activity | `service/DashboardService.java`, `pages/Dashboard.js` |
| AI Data Engineer | Chat: "create a pipeline using <URL> every day" (proposal first, you approve), "run <name>", "show status", "explain why my pipeline failed". Gemini answers open questions when a key is set; without a key a rule-based fallback answers from real DB data | `service/AiService.java`, `pages/AiAssistant.js` |
| Data Quality | Per run: total checked, valid, invalid, duplicates, missing values, score 0–100, suggestions | `ProcessingEngine.saveQuality()`, `pages/Quality.js` |
| Monitoring | Execution history: status, fetched/inserted/skipped/failed, duration, error message | `pages/Monitoring.js` |
| Reports | CSV export of executions (login required). CSV only — no PDF | `controller/Controllers.java`, `pages/Reports.js` |
| Scheduler | Every minute, checks enabled pipelines whose interval is due and runs them | `service/PipelineScheduler.java` |

## 4. Key code paths to know

**Running a pipeline** — `ProcessingEngine.run(pipelineId)`:
1. Load pipeline, create an execution row with status `RUNNING`.
2. Call the API with RestTemplate (GET or POST, custom headers if set).
3. `extractItems()` normalises real API shapes: a top-level array
   (GitHub repos), a wrapped array (USGS GeoJSON `{"features": [...]}`,
   Open Library `{"docs": [...]}`), and Open-Meteo hourly parallel
   arrays zipped by timestamp into one record per hour.
4. For each record: empty/null = invalid; count null/blank fields as
   missing; SHA-256 hash of the JSON = its fingerprint. Same hash in
   this batch or already in DB = duplicate, skipped. Otherwise save.
5. Mark execution `SUCCESS` (or `FAILED` with the real error message),
   save counts, duration, and a data-quality row.

**Quality score** — `qualityScore(total, valid, missing)`:
`100 × valid/total − min(20, missing)`, rounded to 1 decimal.
Example: 13 fetched, 13 valid, 0 missing → 100. It is rule-based
validation in Java — Gemini never invents this number.

**Duplicate detection** — SHA-256 hash of each record's JSON, checked
against hashes already stored for that pipeline. Run USGS Earthquakes
twice in a row: first run inserts the day's events, second run inserts
0 (or only brand-new events) and skips the rest as duplicates.

**Login** — password → BCrypt hash stored (never plain text). Login
checks the hash, then `JwtService` signs a token (HS256, secret from
`JWT_SECRET` env var). `JwtAuthenticationFilter` checks the token on
every request; no/invalid/expired token → 401. Frontend stores the
token in localStorage and `src/api.js` attaches it to every call.

**AI assistant** — `AiService.handle()` first checks simple commands
(create/run/status/failure) and answers from the database — those
numbers are verified facts. Only open-ended questions go to Gemini,
with DB facts included in the prompt. Gemini never runs SQL or code,
and an AI-proposed pipeline is created only after you click Approve.

**Database tables** (7): `users`, `pipelines`, `pipeline_executions`,
`collected_records`, `data_quality_results`, `ai_conversations`,
`ai_messages`. Hibernate creates them (`ddl-auto: update`).

## 5. Demo script (5 minutes)

1. Start backend (H2 profile) and frontend — commands in README.
2. Register, log in. Point out: protected pages need the JWT.
3. Data Pipelines → pick **USGS Earthquakes** preset → Create → **Run**.
   Expect: SUCCESS, fetched = M4.5+ events in past day (~10-30, varies),
   inserted = fetched.
4. Run again. Expect: inserted 0, rest skipped — duplicates removed.
5. Dashboard: records match run 1, 1 pipeline, quality score shown.
   Add Bengaluru Weather preset for a 24-record hourly time-series.
6. Data Quality + Monitoring: show the per-run rows.
7. AI Data Engineer: ask "Show status of all pipelines", then
   "Create a pipeline using https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1
   every day" → show the proposal → Approve.
8. Reports: download the CSV.
9. Close with honest limits (next section) — interviewers respect this.

## 6. Likely interview questions

**Why Java/Spring Boot for the backend?**
Layered structure (controller/service/repository), Spring Data JPA for
the database, Spring Security for JWT auth — a standard industry stack
for data/backend roles, and Java is one of my core languages.

**How do you remove duplicates?**
SHA-256 hash of each record's JSON; if that hash already exists for the
pipeline, the record is skipped and counted as a duplicate.

**How is the quality score calculated? Is it ML?**
No ML. Rule-based: share of valid new records minus a capped penalty
for missing values. The AI in this project is the Gemini LLM; I did not
train a custom ML model, and there is no anomaly detection — I kept the
scope to what I can explain clearly.

**Where is the Gemini key kept?**
Only in a backend environment variable. The frontend never sees it.
Without a key, the assistant falls back to rule-based answers from the
database, so the app still works.

**What if the external API is down?**
The run is recorded as FAILED with the real error message in Monitoring,
and the AI assistant can explain the latest failure. Nothing is faked
as success.

**How does scheduling work?**
A Spring `@Scheduled` job runs every minute and executes enabled
pipelines whose `scheduleIntervalMinutes` interval has passed since
`lastRunAt`.

**H2 vs MySQL?**
H2 in-memory for quick local demo/testing (data disappears on stop);
MySQL profile for real use. Same JPA code, only config changes.

**What would you improve next?**
Per-user data separation (currently all logged-in users see all
pipelines), PDF reports, encrypting stored pipeline header credentials,
and anomaly alerts on record counts — only after I can explain them.

## 7. Honest limits — say these plainly

- **Live Gemini** needs your own `GEMINI_API_KEY`; request/response
  handling is unit-tested with mocked HTTP, fallback is verified, but a
  live Gemini call has not been run yet.
- **Real external API fetch from Java** is verified (31 Dec 2026):
  USGS 13 fetched/inserted then 0 inserted/13 duplicates skipped;
  Open-Meteo Bengaluru 24 hourly inserted then 0/24 skipped; dashboard
  37 records. Counts vary by day for USGS.
- **Docker** configs are ready but images have not been built yet
  (no Docker in the build environment).
- **Not deployed yet** — Render/Railway + Vercel steps are in the README.
- **CSV reports only**, no PDF. **No custom ML model, no anomaly
  detection.** Single user role; pipeline header credentials are stored
  as entered.
- Verified so far: 18 backend tests passing (incl. CSV upload), frontend production build,
  JWT auth end-to-end, MariaDB profile smoke test. Full checklist in
  the README.
