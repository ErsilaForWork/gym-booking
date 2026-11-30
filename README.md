# Gym Booking System

## Assessment details

| Item | Information |
| --- | --- |
| Lecture day and time | Monday, 16:00–19:00 |
| Group number and name | 12 — TODO (group name) |
| Team number | 12 |
| Project name | Gym Booking System |

## Team contributions

The usernames and areas below are based on GitHub commit author metadata and changed files. Confirm that these accounts belong to the assessment team and fill in each student ID; no full names are included.

| Student ID | GitHub username | My contribution |
| --- | --- | --- |
| TODO | AsekeDev | Trainer catalog and profile APIs, search/filtering, subscription system, and related backend tests. |
| TODO | Ersilago1 | Wallet/payment and booking integration, rewards, and related backend tests. |
| TODO | Bibar1s | RU/KK/EN training localization and related backend tests. |
| TODO | TODO | TODO — confirm contribution from Git history. |
| TODO | TODO | TODO — confirm contribution from Git history. |

## Project overview

Gym Booking System is a Java/Spring Boot backend for managing trainers, training sessions, bookings, attendance, reviews, wallet operations, and subscriptions. It exposes a REST API under `/api/v1`; the repository does not include a student, trainer, or administrator frontend. A browser or API client must integrate with the API and its JWT cookie authentication.

The application uses a single PostgreSQL database managed by Flyway. Email verification uses SMTP; Docker Compose provides Mailpit for local email capture. Booking and subscription payments use an internal wallet/ledger simulation. No external payment gateway is integrated.

## Main system functionality

- Register students/trainers, verify email, sign in/out, and manage profiles/passwords.
- Browse and search trainer profiles by text and minimum rating.
- Publish and browse training sessions; training titles and locations support Russian, Kazakh, and English.
- Book or cancel training, including wallet payment or a purchased subscription.
- Manage wallet balances and idempotent top-up/withdrawal operations.
- Create/purchase subscription plans; manage attendance, completion, training feedback, and trainer reviews.
- Provide limited administrator APIs to list users and delete training records.

Full API contracts and examples are in [contracts.md](contracts.md). The repository also contains a Postman collection at [.postman-unified-import.json](.postman-unified-import.json).

## Mandatory demo components: actual status

“Works” and “Partly” distinguish implemented backend APIs from a finished user-facing feature. There is no frontend source in this repository.

| Component | Status | Evidence and scope |
| --- | --- | --- |
| Five or more working functions | Works (backend APIs) | Authentication, trainer search/profile, training catalog/publication, booking, wallet, subscriptions, reviews/feedback, attendance, and limited admin endpoints are implemented and have unit tests. No user interface is included. |
| Multi-language support | Partly | Training APIs accept and return RU/KK/EN content. A localized frontend and localization of the complete user experience are not included. |
| Search | Partly | `GET /api/v1/trainers` supports `search` and `minRating`. Frontend search/filter controls are not included. |
| Admin panel | Partly | Admin APIs list users and delete trainings; environment-based bootstrap protects the initial administrator. There is no admin UI or full admin-management feature set. |

## Technology stack

| Component | Version / implementation |
| --- | --- |
| Java | 25 |
| Spring Boot | 4.1.2 |
| Build | Maven; Docker build uses Maven 3.9 |
| Persistence | Spring Data JPA / Hibernate |
| Database | PostgreSQL 17 |
| Schema migration | Flyway |
| Authentication | Spring Security, JWT (HS256) in an HTTP cookie, role-based authorization |
| Email | Spring Mail; local Compose SMTP capture by Mailpit v1.33.1 |
| Containerization | Docker Compose |

Dependency versions are declared in [pom.xml](pom.xml). No frontend framework or external payment SDK is present.

## Prerequisites

- JDK 25 for running the backend or tests locally.
- Maven 3.9 or later for local build/test commands.
- Docker Desktop or Docker Engine with the Compose plugin for the container setup.
- Node.js 20.6 or later for the optional, dependency-free demo seed script.
- A local `.env` file configured as described below.

## Environment configuration

The real `.env` file is local-only and is ignored by Git. **Do not overwrite an existing `.env`**; it may contain local database settings. If there is no `.env`, copy the example:

```powershell
Copy-Item .env.example .env
```

```sh
cp .env.example .env
```

Edit `.env` before startup. At minimum:

- Set `POSTGRES_PASSWORD` to a strong local database password.
- Set `APP_JWT_SECRET` to a newly generated random value of at least 32 UTF-8 bytes (for example, `openssl rand -base64 48`).
- Set `APP_INITIAL_ADMIN_EMAIL` and `APP_INITIAL_ADMIN_PASSWORD` to initialize the migrated administrator. Use a unique local email and a password that meets the application's password policy; do not reuse a shared or production password.
- Keep `POSTGRES_USER` consistent with the local database account if using an existing database.
- Set `DEMO_TRAINER_PASSWORD` and `DEMO_STUDENT_PASSWORD` locally before using the optional seed script. The example emails use the reserved `.test` domain.
- Keep the sample SMTP settings for local Mailpit. When running the backend directly on your machine, an authenticated SMTP server can be configured with credentials stored only in your local `.env`.
- If the SMTP server requires authentication, configure `SMTP_USERNAME` and `EMAIL_PASSWORD` locally and enable `SMTP_AUTH`; these are optional and are not needed for the supplied Mailpit service.

The committed `.env.example` intentionally leaves required secrets blank. Do not start the app until you have set them. Never commit `.env`, real SMTP credentials, database passwords, or JWT secrets.

| Variable | Required | Purpose |
| --- | --- | --- |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Yes | PostgreSQL account used by the app and Compose database. |
| `APP_JWT_SECRET` | Yes | HS256 signing key; at least 32 UTF-8 bytes. |
| `APP_INITIAL_ADMIN_EMAIL`, `APP_INITIAL_ADMIN_PASSWORD` | First bootstrap only | Replaces the locked legacy seed credentials once. Set both or leave both blank; existing customized administrator credentials are not overwritten. |
| `DEMO_TRAINER_EMAIL`, `DEMO_TRAINER_PASSWORD`, `DEMO_STUDENT_EMAIL`, `DEMO_STUDENT_PASSWORD` | Optional demo seed | Fictional API accounts; passwords stay in the local `.env`. |
| `DEMO_API_URL` | No | API base URL for the seed script; defaults to `http://localhost:8080`. |
| `APP_PUBLIC_BASE_URL` | No | Base URL used in verification links; defaults to `http://localhost:8080`. |
| `SENDING_EMAIL` | No | Verification-email sender; defaults to a local test address. |
| `SMTP_HOST`, `SMTP_PORT` | No | SMTP connection; local defaults are `localhost` and `1025`. Compose points the app to Mailpit. |
| `SMTP_AUTH`, `SMTP_SSL`, `SMTP_STARTTLS` | No | SMTP transport options; defaults are disabled for local Mailpit. |
| `SMTP_USERNAME`, `EMAIL_PASSWORD` | Only for authenticated SMTP | Optional SMTP credentials. Add them only to the local `.env`, never to source control. |
| `APP_COOKIE_SECURE`, `APP_ALLOWED_ORIGINS` | No | Cookie HTTPS behavior and allowed frontend origins; see [application.yml](src/main/resources/application.yml) for defaults. |

The local application reads these optional settings from `.env`. Docker Compose intentionally routes mail to Mailpit and relies on the application defaults for cookie security and allowed origins; it does not forward external SMTP credentials. For local HTTP development, the default cookie setting is not secure-only; use HTTPS and secure cookie settings in a real deployment.

## Database setup

Flyway applies the existing migrations from `src/main/resources/db/migration`, including V10, which locks the unchanged legacy administrator seed without editing an already-applied migration. The application uses Hibernate schema validation rather than automatic schema creation. PostgreSQL 17 is required by the supplied Compose configuration.

The Compose database is named `gym_booking`, listens on `127.0.0.1:5433` on the host, and persists data in the `postgres-data` volume. Use a fresh local database for demo data; do not run destructive resets against shared or valuable data.

## Install and start

### Start everything with Docker Compose

From the repository root, configure `.env`, then run:

```sh
docker compose up --build
```

The API is at `http://localhost:8080/api/v1`. Mailpit's web interface is at `http://127.0.0.1:8025`. Stop containers with `Ctrl+C`; use `docker compose down` to stop and remove containers while retaining the database volume.

### Run the backend locally with Compose services

Start PostgreSQL and Mailpit:

```sh
docker compose up -d db mailpit
```

Then, from the repository root with JDK 25 and `.env` configured:

```sh
mvn spring-boot:run
```

Alternatively, run `GymBookingApplication` from an IDE with the project root as the working directory. The default local application configuration connects to PostgreSQL at `localhost:5433` and SMTP at `localhost:1025`.

## Demo access

Use the included Postman collection or another API client with [contracts.md](contracts.md). For reproducible fictional student/trainer accounts, training, plans, a subscription booking, and a trainer review, follow [seed/README.md](seed/README.md). The first seed run registers accounts; verify their messages in Mailpit, then rerun the script. Authenticated API calls use the JWT cookie set by the API.

The existing V2 migration inserts a legacy administrator record. V10 changes only that record when its original hash is still unchanged. At startup, set both `APP_INITIAL_ADMIN_EMAIL` and `APP_INITIAL_ADMIN_PASSWORD` to initialize it. If both are omitted, the account remains locked and startup continues; if only one is set, startup reports a configuration error. Custom administrator credentials are not overwritten. Never deploy a local demo password as-is.

## Tests

Run the existing unit-test suite from the repository root:

```sh
mvn test
```

The unit tests are intended to run without starting the application, Docker, or PostgreSQL. The optional Node seed-script unit tests are:

```sh
node --test seed/demo-seed.test.mjs
```

No frontend or end-to-end UI test suite is included.

## Security notes

- `.env.example` previously contained credential-like values; it now contains safe placeholders. Do not reuse any earlier values.
- GitHub history includes a change to `.env.example` that introduced real-looking values (`34d47c979a1d8d88f0c5d1091f5bbefb758ac95`). Treat any value that may have been used outside disposable local development as compromised and rotate it.
- The legacy administrator was inserted by `V2__seed_admin.sql`. `V10__secure_legacy_admin_bootstrap.sql` locks the unchanged seeded credential and the application bootstraps a replacement from environment settings. Existing Git history still contains the original migration; coordinate any history cleanup and rotation with the repository owner. Do not rewrite history or force-push.
- The local `.env` was not changed and its values were not displayed. Its existing keys are represented in `.env.example`; add the new administrator/demo variables locally before using those flows. Keep `.env` untracked.

## Project documentation

- [Aim and objectives](docs/aim-and-objectives.md)
- [Competitor analysis](docs/competitor-analysis.md)
- [SWOT analysis](docs/swot-analysis.md)
- [Use-case diagram](docs/use-case-diagram.md)
- [ER diagram](docs/er-diagram.md)
- [Architecture diagram](docs/architecture-diagram.md)
- [End-term checklist](docs/endterm-checklist.md)
- [Individual contribution evidence](docs/individual-contribution-evidence.md)
- [Group report materials](docs/group-report-materials.md)
- [AI usage declaration](AI_USAGE.md)
