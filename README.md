# IntelliFlow – AI-Powered Intelligent Data Pipeline Platform

IntelliFlow collects data from external REST APIs, cleans/validates it in Java,
removes duplicates, stores records in a database, monitors executions,
computes data-quality scores from real validation, and lets you ask an AI
assistant (Google Gemini, called only from the backend) about your pipelines.
Dashboard numbers come from the database — nothing is hardcoded.
There is no custom-trained ML model: the AI is the Gemini LLM, and the
quality score is rule-based validation. Anomaly detection is not included.

Built by **Vinutha V** — B.E. CSE (Data Science), 2027.
Project guide in simple words: [docs/UNDERSTAND_INTELLIFLOW.md](docs/UNDERSTAND_INTELLIFLOW.md)

**Live demo:** https://intelli-flow-green.vercel.app
(React frontend on Vercel Hobby; Spring Boot backend on Light Cloud free
plan with H2 demo database — data resets when the backend restarts, and
the free backend may take a few seconds to wake. Register, then run a
sample pipeline.)

## Screenshots
Real screenshots from a local H2 demo run (31 December 2026) with seeded
sample data. Live external fetching was verified separately the same
day (see checklist); screenshots predate the relevant-API presets.

![Dashboard](docs/screenshots/dashboard.png)
![Data Pipelines](docs/screenshots/pipelines.png)
![AI Data Engineer](docs/screenshots/ai-assistant.png)
![Data Quality](docs/screenshots/data-quality.png)

## Stack
- Frontend: React 18, React Router, Axios, Recharts (`intelliflow-frontend/`)
- Backend: Java 21, Spring Boot 3.3, Spring Data JPA, Spring Security + JWT (JJWT), BCrypt
- Database: MySQL 8 for real use; H2 in-memory profile for quick local testing
- AI: Google Gemini via REST, key from environment; rule-based fallback without a key

## Prerequisites
Java 21+, Maven 3.9+, Node 20+. MySQL 8+ only if you use the MySQL profile.

---

## Run locally (easiest: H2, no MySQL needed)

Terminal 1 — backend:
```bash
cd intelliflow-backend
mvn spring-boot:run -Dspring-boot.run.profiles=h2
# http://localhost:8080  — verify: GET http://localhost:8080/api/health
```
H2 data is in-memory and disappears when the backend stops.
H2 console (local h2 profile only): http://localhost:8080/h2-console
(JDBC URL `jdbc:h2:mem:intelliflow`, user `sa`, empty password).

Terminal 2 — frontend:
```bash
cd intelliflow-frontend
npm install
npm start
# http://localhost:3000  (dev proxy forwards /api to :8080)
```

Then: Register → Data Pipelines → pick the **USGS Earthquakes** preset
(real-time earthquake events, no API key) → Create → Run → check
Dashboard, Monitoring, Data Quality, Reports. Login is required:
protected API routes return 401 without a valid JWT.

## Run with MySQL (real database)

```sql
CREATE DATABASE intelliflow_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```
```bash
cd intelliflow-backend
export DB_URL='jdbc:mysql://localhost:3306/intelliflow_db?createDatabaseIfNotExist=true'
export DB_USERNAME=root
export DB_PASSWORD='<your mysql password>'
export JWT_SECRET='<long random secret, at least 32 characters>'
export GEMINI_API_KEY='<optional, see below>'
mvn spring-boot:run
```
Tables are created/updated automatically by Hibernate (`ddl-auto: update`).
Reference schema: `intelliflow-backend/src/main/resources/db/schema.sql`.

## Gemini API key (optional)
Get a key from Google AI Studio, then set it **only on the backend**:
```bash
export GEMINI_API_KEY='<your key>'
export GEMINI_MODEL=gemini-3.5-flash-lite   # optional, this is the default
```
Model names retire over time — if Gemini returns 404, check the current
model list in Google AI Studio and set `GEMINI_MODEL` to a listed model.
Never put the key in frontend code or commit it. Without a key, the AI
assistant still answers status/count/failure questions from real DB data
and proposes pipelines for approval (rule-based fallback); open-ended
questions need the key.

## Sample pipelines — relevant public data (no API key needed)
These are real data sources a data team would actually ingest, chosen
over toy/fake-data APIs. All four are presets on the Data Pipelines page.

| Name | Why it is relevant | URL | Shape |
|---|---|---|---|
| USGS Earthquakes (M4.5+, past day) | Real-time event stream: new events appear, counts change — exactly what monitoring/quality checks are for | `https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson` | GeoJSON `{"features":[...]}` |
| Bengaluru Weather (hourly) | Time-series ingestion: one record per hour (temperature, humidity, precipitation) | `https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1` | Open-Meteo hourly parallel arrays, zipped into hourly records |
| Spring Framework Repos | Software/engineering data: public GitHub repositories, updated over time | `https://api.github.com/orgs/spring-projects/repos?per_page=20&sort=updated` | top-level array |
| Data Engineering Books | Catalogue/reference data from Open Library | `https://openlibrary.org/search.json?q=data+engineering&limit=20&fields=key,title,author_name,first_publish_year` | `{"docs":[...]}` |

Optional extra only: DummyJSON products
(`https://dummyjson.com/products?limit=20`) if you want an e-commerce
catalogue shape — it is sample data, so it is not the main demo.

AI assistant examples:
- `Create a pipeline using https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson every day`
  (a proposal appears; nothing is created until you click Approve)
- `Run USGS Earthquakes (M4.5+, past day)`
- `Show status of all pipelines`
- `Explain why my pipeline failed`

Scheduled pipelines: set `scheduleIntervalMinutes` on a pipeline; a
background scheduler runs due enabled pipelines every minute.

## Tests
```bash
cd intelliflow-backend
mvn test
```
18 tests: processing engine (insert/dedupe/invalid/missing/quality/failure, CSV upload),
JWT (round-trip, tampered, wrong secret, expired), auth (BCrypt hash,
wrong/correct password), pipeline service, Gemini request/response handling
(mocked HTTP: documented endpoint/header/body, multi-part answer parsing,
fallback on error/blocked response), and a full H2 integration test
(401 without token, register/login, pipeline CRUD + run + dedupe re-run,
dashboard, quality, CSV, AI proposal + approval, toggle, delete).
Note: in the integration test the external HTTP call is mocked for
determinism; the live fetch is verified separately (below). `mvn test`
needs internet only to download Maven dependencies once.

## Real external API test (verified 31 December 2026)
Verified live from the Java backend (H2 profile): USGS Earthquakes
run 1 fetched 13, inserted 13; run 2 fetched 13, inserted 0, skipped 13
duplicates. Bengaluru Weather (Open-Meteo) run 1 fetched 24 hourly
records, inserted 24; run 2 inserted 0, skipped 24. Dashboard then
showed 37 total records, 2 pipelines, 4 successful executions;
first-run quality score 100 for both. To repeat on your machine:
1. Start backend (H2 profile) and frontend as above.
2. Register, create the **USGS Earthquakes** preset
   (`https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson`), click **Run**.
   Expected: status `SUCCESS`, fetched = number of M4.5+ events in the
   past day (varies, typically ~10-30), inserted = fetched on first run.
3. Click **Run** again straight away. Expected: inserted 0 (or only any
   brand-new events), the rest skipped as duplicates.
4. Dashboard total records matches run 1; Data Quality shows the run's
   score. Repeat with Bengaluru Weather (24 hourly records) as a
   time-series source.

## Deployment

Live demo (31 December 2026): frontend
https://intelli-flow-green.vercel.app on Vercel Hobby, backend
https://main-intelliflow-vinuthas-workspace.light-cloud.io on Light Cloud
free plan (root Dockerfile, H2 profile, `JWT_SECRET` and
`CORS_ALLOWED_ORIGINS` set in the platform dashboard). Health:
`GET /api/health` → `{"status":"UP","app":"IntelliFlow"}`.
Secrets go in the platform dashboard, never in code. Other options:

### Option A: Docker Compose (any VM / your laptop)
```bash
cp .env.example .env   # edit DB_PASSWORD and JWT_SECRET in .env
docker compose up --build
# Frontend http://localhost:3000, backend http://localhost:8080/api/health
```
Compose runs MySQL + backend + frontend (nginx). Data persists in the
`intelliflow-mysql` volume.

### Option B: Render (backend) + Vercel (frontend) + hosted MySQL
1. Create a hosted MySQL (Railway MySQL, Aiven, etc.). Note host/port/db/user/password.
2. Render → New → Blueprint → select this repo (`render.yaml` is included),
   or New Web Service with Docker, Dockerfile `intelliflow-backend/Dockerfile`.
   Set env vars: `DB_URL=jdbc:mysql://<host>:<port>/intelliflow_db`,
   `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (long random),
   `GEMINI_API_KEY` (optional), `CORS_ALLOWED_ORIGINS=https://<your-app>.vercel.app`.
   Health check path: `/api/health`. Render injects `PORT` automatically.
3. Vercel → import repo, root directory `intelliflow-frontend`,
   framework Create React App. Set env var
   `REACT_APP_API_BASE_URL=https://<your-backend>.onrender.com/api`
   (build-time variable — redeploy after changing it).
   `vercel.json` already handles React Router rewrites.
4. Open the Vercel URL, register, run the USGS Earthquakes sample pipeline,
   and confirm Dashboard counts. That is your live demo link.

### Option C: Railway (backend + MySQL) + Vercel (frontend)
Railway → New Project → add MySQL, add service from repo with Dockerfile
`intelliflow-backend/Dockerfile`; set the same env vars as Render using
Railway's MySQL connection values. Frontend on Vercel as above.

## API
Public: `GET /api/health`, `POST /api/auth/register`, `POST /api/auth/login`.
All other routes need header `Authorization: Bearer <JWT from login>`.

| Method | Path | Purpose |
|---|---|---|
| GET/POST | /api/pipelines | List / create pipelines |
| GET/PUT/DELETE | /api/pipelines/{id} | Get / update / delete (children cleaned up) |
| POST | /api/pipelines/{id}/run, /toggle | Execute / enable-disable |
| POST | /api/pipelines/upload-csv | Upload CSV file (multipart `file`, optional `name`); same validation/dedupe/quality as API pipelines. Sample: `docs/sample-data.csv` |
| GET | /api/dashboard | DB-backed stats |
| GET | /api/executions, /api/quality, /api/records | Monitoring, quality, records |
| GET | /api/reports/executions.csv | CSV export (JWT required) |
| POST | /api/ai/chat | AI assistant |
| POST | /api/ai/approve-pipeline | Create AI-proposed pipeline after approval |

## Security notes
- JWT (HS256, JJWT) signed with `JWT_SECRET`; 24h expiry by default
  (`JWT_EXPIRATION_MS`). Frontend stores the token in localStorage and
  sends it on every request; logout clears it; 401 redirects to login.
- Passwords stored only as BCrypt hashes. Stateless API, no sessions.
- CORS origins from `CORS_ALLOWED_ORIGINS` (default `http://localhost:3000`).
- Gemini key and DB password from environment variables, never frontend.
- Gemini never executes SQL/code; operations go through backend services,
  and AI pipeline creation requires explicit user approval.
- H2 console is exposed only under the local `h2` profile.
- Known limits: single user role (no admin/per-user data separation —
  all logged-in users see all pipelines), CSV reports only (no PDF),
  pipeline header credentials are stored as entered in the DB.

## Verified feature checklist (December 2026 build passes)

Verified = actually run and observed. Anything else is listed as
pending/blocked with the reason — not claimed as working.

| Feature | Status | Evidence |
|---|---|---|
| Backend compiles (Java 21, Spring Boot) | ✅ Verified | `mvn test` + `mvn package` BUILD SUCCESS, jar built |
| Backend tests | ✅ Verified | 18 tests, 0 failures (processing, CSV upload, JWT, auth, pipeline, Gemini mocked, H2 integration) |
| CSV upload | ✅ Verified 31 Dec 2026 | `POST /api/pipelines/upload-csv` (JWT, multipart) parses header + quoted fields, reuses validation/dedupe/quality/storage; sample `docs/sample-data.csv`: 7 fetched, 4 inserted, 1 duplicate skipped, 2 invalid, quality 55.1 (unit test + live upload) |
| Frontend production build | ✅ Verified | `npm run build` compiled successfully |
| Health endpoint public | ✅ Verified | Smoke: `GET /api/health` → 200 `{"status":"UP"}` |
| Protected routes reject no/bad token | ✅ Verified | Smoke + integration test: 401 without token and with bad token |
| Register / login / wrong password | ✅ Verified | Smoke: register 200 (3-part JWT), login 200, wrong password 400 |
| BCrypt password storage | ✅ Verified | Unit test: stored hash starts `$2`, matches only correct password |
| JWT expiry/tamper rejection | ✅ Verified | Unit tests: expired, tampered, wrong-secret tokens rejected |
| Pipeline create/list/toggle/delete | ✅ Verified | Integration test incl. delete after runs (child-row cleanup) |
| Processing: insert, dedupe, invalid, missing, quality score | ✅ Verified | Unit + integration tests with USGS GeoJSON / Open-Meteo-shaped payloads |
| Dashboard/monitoring/quality from DB | ✅ Verified | Integration test + smoke responses from H2 |
| CSV export (auth required) | ✅ Verified | Smoke: 401 without token, CSV with token |
| AI assistant fallback + proposal/approval | ✅ Verified | Integration test + smoke (no Gemini key set) |
| Sample APIs reachable | ✅ Verified | curl 31 Dec 2026: USGS, Open-Meteo, GitHub, Open Library, DummyJSON all HTTP 200 with expected shapes (REST Countries v3.1 checked and rejected — deprecated) |
| Real external API run from Java (socket) | ✅ Verified 31 Dec 2026 | Live backend (H2): USGS run 1 fetched 13/inserted 13, run 2 inserted 0/skipped 13; Open-Meteo Bengaluru run 1 fetched 24/inserted 24, run 2 inserted 0/skipped 24. Dashboard: 37 records, 2 pipelines, 4 successful executions; first-run quality 100 both. |
| Gemini live answers | ✅ Verified 31 Dec 2026 | Free-tier `GEMINI_API_KEY` set in Light Cloud backend env; live AI chat returned a Gemini-generated ETL tip grounded in current system status. Rule-based fallback also verified without a key. |
| MySQL profile run | ✅ Verified (MariaDB) | Backend connected to MariaDB 11.4.5, Hibernate created all 7 tables, and register/login/401/pipeline-create/dashboard/AI-fallback checks passed with rows confirmed in the DB. MySQL 8 over TCP is still to confirm locally. |
| Docker images build | ✅ Verified (hosted) | Root Dockerfile built and ran on Back4app (temporary URL, 31 Dec 2026) and Light Cloud (permanent backend). Local `docker compose up --build` with MySQL is still untested. |
| Deployed live link | ✅ Verified 31 Dec 2026 | Frontend https://intelli-flow-green.vercel.app (Vercel Hobby), backend https://main-intelliflow-vinuthas-workspace.light-cloud.io (Light Cloud free, H2 demo DB), health UP, CORS allowed for the Vercel origin. |
| PDF reports | ❌ Not included | CSV only. |
| Anomaly detection / custom ML model | ❌ Not included | By decision: not mandatory; AI = Gemini, quality = rules. |

## Structure
```
intelliflow/
├── intelliflow-backend/    Spring Boot (controller/service/repository/entity/dto/security)
│   └── Dockerfile
├── intelliflow-frontend/   React (Dashboard, Pipelines, AI, Monitoring, Quality, Reports, Login)
│   ├── Dockerfile, nginx.conf, vercel.json
├── docker-compose.yml      MySQL + backend + frontend
├── render.yaml             Render blueprint for the backend
├── docs/                   Plain-language project guide
└── .env.example            All environment variables, no real secrets
```
