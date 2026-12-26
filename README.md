# RailSync

RailSync is a railway reservation prototype with a React client and Spring Boot API. It demonstrates concurrent seat holds, segment-aware inventory, idempotent payment simulation, and event-driven availability updates. Train services and payments are simulated; it does not connect to railway operators or sell real tickets.

## Features

- Search seeded train services and inspect ordered routes and coach layouts.
- Reserve seats for a stop interval with PostgreSQL locking and an exclusion constraint. Adjacent journeys can reuse the same seat.
- JWT registration/login, booking history, hold expiry, and release.
- Simulated payment success, failure, and pending outcomes with idempotent callbacks and confirmation recovery.
- Redis-backed live availability notifications and Kafka outbox publishing with idempotent event consumption.
- Booking assistant with a deterministic local provider and optional OpenAI Responses API provider. The assistant can recommend trips but cannot reserve or confirm seats.
- Admin summary dashboard, readiness/health endpoints, and Swagger UI.

## Run the complete stack

Requirements: Docker Desktop with Compose. From the repository root:

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Open <http://localhost:3000>. The API is at <http://localhost:8080>; Swagger UI is at <http://localhost:8080/swagger-ui>. Compose maps PostgreSQL to host port 5433 by default to avoid clashing with a local PostgreSQL install. Change ports or credentials in `.env` before startup if needed. The demo login defaults to `demo@railsync.local` / `railsync-demo`; these are for local development only.

To enable the OpenAI assistant, set `RAILSYNC_AI_PROVIDER=openai` and `OPENAI_API_KEY` in `.env`, then restart the stack. The default provider is `mock`, which works without an API key.

Useful commands:

```powershell
docker compose ps
docker compose logs -f api
docker compose down
```

Named volumes retain local database, Redis, and Kafka data across restarts. To remove all local data as well, run `docker compose down -v`.

## Run services separately

Requirements: Java 21, Maven 3.9+, Node.js 22+, and Docker Desktop.

```powershell
docker compose up -d postgres redis kafka
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5433/railsync'
$env:SPRING_DATASOURCE_USERNAME = 'railsync'
$env:SPRING_DATASOURCE_PASSWORD = 'railsync'
mvn spring-boot:run
```

In another terminal:

```powershell
cd frontend
npm ci
npm run dev
```

Vite serves the client at <http://localhost:5173>. It calls the API on port 8080.

## Main API routes

| Method | Route | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Create an account and return a JWT |
| `POST` | `/api/v1/auth/login` | Sign in and return a JWT |
| `GET` | `/api/v1/auth/me` | Read the authenticated profile |
| `GET` | `/api/v1/trains?origin=HYB&destination=MAS&date=YYYY-MM-DD` | Search services |
| `GET` | `/api/v1/trains/{id}/route` | Read ordered stops |
| `GET` | `/api/v1/trains/{id}/coaches?date=YYYY-MM-DD&fromStopOrder=0&toStopOrder=2&travelClass=SLEEPER` | Read segment availability |
| `POST` | `/api/v1/bookings/holds` | Hold selected seats (requires `Idempotency-Key`) |
| `GET` | `/api/v1/bookings` | List the current user's bookings |
| `GET` | `/api/v1/bookings/{id}` | Read a booking |
| `DELETE` | `/api/v1/bookings/{id}/hold` | Release an active hold |
| `POST` | `/api/v1/bookings/{id}/payments` | Run a simulated payment |
| `POST` | `/api/v1/payments/callback` | Apply a simulated gateway callback |
| `POST` | `/api/v1/assistant/recommendations` | Ask for journey recommendations |
| `GET` | `/api/v1/health/ready` | Check application and database readiness |

Full request and response schemas are available in Swagger UI and `/api-docs`.

## Configuration

Compose reads optional overrides from `.env`. `.env.example` lists the supported development settings. Important settings include `POSTGRES_PASSWORD`, `RAILSYNC_DEMO_USERNAME`, `RAILSYNC_DEMO_PASSWORD`, `RAILSYNC_ADMIN_USERNAME`, `RAILSYNC_ADMIN_PASSWORD`, `RAILSYNC_JWT_SECRET`, `RAILSYNC_AI_PROVIDER`, and `OPENAI_API_KEY`. Keep real credentials out of Git and replace development secrets before any deployment.

Flyway owns schema changes. PostgreSQL is required because the inventory invariant uses `btree_gist` and a GiST exclusion constraint; H2 is not a supported substitute.

## Verification

```powershell
mvn test
cd frontend
npm ci
npm run build
```

The backend integration tests use Testcontainers and need access to Docker. GitHub Actions runs the backend and frontend checks on pushes and pull requests.

## Project layout

```text
src/main/java/com/railsync/   Spring Boot domains and API
src/main/resources/db/        Flyway migrations and seeded demo data
src/test/                     PostgreSQL integration tests
frontend/                     React, TypeScript, and Vite client
compose.yaml                  PostgreSQL, Redis, Kafka, API, and web client
```

## Scope

The routes and schedules are demonstration data treated as daily services. Payment handling is a simulation. Production deployment would need operator timetable/inventory integration, real payment gateway credentials and reconciliation, threat modeling, secret management, operational monitoring, and load tests against the target environment.
