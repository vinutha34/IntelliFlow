# IntelliFlow – AI-Powered Intelligent Data Pipeline Platform

IntelliFlow collects data from external REST APIs and CSV files, cleans and
validates it in Java, removes duplicates, stores records in a database,
monitors executions, computes data-quality scores from real validation, and
lets you ask an AI assistant (Google Gemini, called only from the backend)
about your pipelines. Dashboard numbers come from the database.

Built by **Vinutha V** — B.E. CSE (Data Science), 2027.

**Live demo:** https://intelli-flow-green.vercel.app
**GitHub:** https://github.com/vinutha34/IntelliFlow
**Project guide in simple words:** [docs/UNDERSTAND_INTELLIFLOW.md](docs/UNDERSTAND_INTELLIFLOW.md)

On the live demo, click **Try demo — one click** to explore sample data from four tested pipelines — USGS earthquakes, Bengaluru weather, GitHub repositories and a CSV upload (no sign-up) — or register and run a sample pipeline / upload a CSV.
Each demo click creates a **private temporary workspace**: you only see your
own pipelines, records and AI chat, and the demo user and its data are
deleted automatically after 24 hours (nothing is stored permanently).
Registered users also only see their own data.
The free backend may take a few seconds to wake, and demo data resets when
it restarts.

## Screenshots

![Dashboard](docs/screenshots/dashboard.png)
![Data Pipelines](docs/screenshots/pipelines.png)
![AI Data Engineer](docs/screenshots/ai-assistant.png)
![Data Quality](docs/screenshots/data-quality.png)

## Stack

- Frontend: React 18, React Router, Axios, Recharts (`intelliflow-frontend/`)
- Backend: Java 21, Spring Boot 3.3, Spring Data JPA, Spring Security + JWT, BCrypt
- Database: MySQL 8; H2 in-memory profile for quick local testing and the live demo
- AI: Google Gemini via REST, key from the backend environment, with a
  rule-based fallback that answers from real database data

## Features

- **API pipelines** — create a pipeline for a REST API URL, run it manually
  or on a schedule, enable/disable, and view execution history
- **CSV upload** — upload your own CSV file; it goes through the same
  validation, deduplication, quality scoring and storage as API data
- **Validation and deduplication** — missing values, invalid formats and
  duplicate records (SHA-256 fingerprint) are detected and counted
- **Data-quality scoring** — per-run score with valid / invalid / duplicate /
  missing counts and improvement suggestions
- **Secure login** — JWT authentication with BCrypt-hashed passwords;
  protected routes require a valid token
- **Gemini AI assistant** — ask in plain English to propose a pipeline
  (created only after your approval), run a pipeline, show status, or
  explain a failure
- **Dashboard and monitoring** — records, pipelines, successful/failed runs,
  average quality and execution history, all from the database
- **CSV reports** — download execution reports as CSV

## Run locally

Prerequisites: Java 21+, Maven 3.9+, Node 20+.

Terminal 1 — backend (H2 profile, no MySQL needed):
```bash
cd intelliflow-backend
mvn spring-boot:run -Dspring-boot.run.profiles=h2
# http://localhost:8080 — verify: GET http://localhost:8080/api/health
```

Terminal 2 — frontend:
```bash
cd intelliflow-frontend
npm install
npm start
# http://localhost:3000
```

Then: Register → Data Pipelines → pick the **USGS Earthquakes** preset →
Create → Run → check Dashboard, Monitoring, Data Quality and Reports.

To run with MySQL instead, create the database and set the environment
variables, then start the backend without the `h2` profile:
```bash
export DB_URL='jdbc:mysql://localhost:3306/intelliflow_db?createDatabaseIfNotExist=true'
export DB_USERNAME=root
export DB_PASSWORD='<your mysql password>'
export JWT_SECRET='<long random secret, at least 32 characters>'
export GEMINI_API_KEY='<your Gemini key from Google AI Studio>'
cd intelliflow-backend && mvn spring-boot:run
```
Tables are created automatically by Hibernate. Secrets stay in environment
variables — never in frontend code or in the repo. See `.env.example`.

## Sample pipelines and CSV

Real public data sources, no API key needed — all four are presets on the
Data Pipelines page:

| Name | Data | URL |
|---|---|---|
| USGS Earthquakes (M4.5+, past day) | Real-time earthquake events | `https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson` |
| Bengaluru Weather (hourly) | Hourly temperature, humidity, precipitation | `https://api.open-meteo.com/v1/forecast?latitude=12.97&longitude=77.59&hourly=temperature_2m,relative_humidity_2m,precipitation&forecast_days=1` |
| Spring Framework Repos | Public GitHub repositories | `https://api.github.com/orgs/spring-projects/repos?per_page=20&sort=updated` |
| Data Engineering Books | Open Library catalogue | `https://openlibrary.org/search.json?q=data+engineering&limit=20&fields=key,title,author_name,first_publish_year` |

Sample CSV: [docs/sample-data.csv](docs/sample-data.csv) — upload it on the
Data Pipelines page to see validation, deduplication and quality scoring
(7 rows: 4 inserted, 1 duplicate skipped, 2 invalid, quality 55.1).

AI assistant examples:
- `Create a pipeline using https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson every day`
- `Run USGS Earthquakes (M4.5+, past day)`
- `Show status of all pipelines`
- `Explain why my pipeline failed`

## Tests

```bash
cd intelliflow-backend
mvn test
```

18 backend tests, all passing: processing engine (insert, dedupe, invalid,
missing, quality score, API failure, CSV upload), JWT (round-trip, tampered,
wrong secret, expired), auth (BCrypt, wrong/correct password), pipeline
service, Gemini request/response handling, and a full H2 integration test
(register/login, pipeline run and dedupe re-run, dashboard, quality, CSV
export, AI proposal and approval).

Verified live on 31 December 2026: USGS Earthquakes fetched and inserted
13 records, and a second run skipped all 13 as duplicates; Bengaluru
Weather inserted 24 hourly records. Live Gemini answers were verified on
the deployed backend the same day.

## Deployment

- **Frontend:** https://intelli-flow-green.vercel.app — React app on Vercel
- **Backend:** https://main-intelliflow-vinuthas-workspace.light-cloud.io —
  Spring Boot (root `Dockerfile`, H2 demo profile) on Light Cloud
- Health check: `GET /api/health` → `{"status":"UP","app":"IntelliFlow"}`
- `JWT_SECRET`, `GEMINI_API_KEY` and `CORS_ALLOWED_ORIGINS` are set in the
  Light Cloud environment; `REACT_APP_API_BASE_URL` points the frontend to
  the backend

## API basics

Public: `GET /api/health`, `POST /api/auth/register`, `POST /api/auth/login`.
All other routes need the header `Authorization: Bearer <JWT from login>`.

| Method | Path | Purpose |
|---|---|---|
| GET/POST | /api/pipelines | List / create pipelines |
| GET/PUT/DELETE | /api/pipelines/{id} | Get / update / delete |
| POST | /api/pipelines/{id}/run, /toggle | Execute / enable-disable |
| POST | /api/pipelines/upload-csv | Upload CSV (multipart `file`, optional `name`) |
| GET | /api/dashboard | Database-backed stats |
| GET | /api/executions, /api/quality, /api/records | Monitoring, quality, records |
| GET | /api/reports/executions.csv | CSV report download |
| POST | /api/ai/chat | AI assistant |
| POST | /api/ai/approve-pipeline | Create an AI-proposed pipeline after approval |

## Structure

```
intelliflow/
├── intelliflow-backend/    Spring Boot (controller/service/repository/entity/dto/security)
├── intelliflow-frontend/   React (Dashboard, Pipelines, AI, Monitoring, Quality, Reports, Login)
├── Dockerfile              Backend container for deployment
├── docs/                   Project guide, screenshots, sample CSV
└── .env.example            Environment variables, no real secrets
```
