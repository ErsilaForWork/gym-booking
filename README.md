# Gym Booking System

## Assessment details

| Item | Information |
| --- | --- |
| Lecture day and time | Monday, 16:00–19:00 |
| Group number and name | 12 — Gym Booking |
| Team number | 12 |
| Project name | Gym Booking System |

## Team contributions

The team confirmed the student IDs, GitHub accounts, and contributions below. Contributions cover the wider Gym Booking project, including frontend work maintained outside this backend repository. Historical commits may display an earlier GitHub username; preserve their recorded authorship when citing evidence.

| Student ID | GitHub username | My contribution |
| --- | --- | --- |
| 24B032018 | [AsekeDev](https://github.com/AsekeDev) | Абонементы и информация тренера на стороне backend, согласование API. |
| 24B031915 | [Isakhmet01](https://github.com/Isakhmet01) | Интерфейс кошелька и оплаты, обработка состояний платежа. |
| 24B031770 | [Bibar1s](https://github.com/Bibar1s) | React-интерфейс абонементов, языки, адаптивность и интеграция frontend. |
| 24B031845 | [kurbanbek31](https://github.com/kurbanbek31) | Тестирование абонементов и оплаты, регрессионные проверки и отчёт. |
| 24B032022 | [ErsilaForWork](https://github.com/ErsilaForWork) | Платежи, награды, PostgreSQL и миграции backend. |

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
- To load the optional demo dataset, set `SPRING_PROFILES_ACTIVE=demo`; see [Demo access](#demo-access) for the accounts and passwords.
- Keep the sample SMTP settings for local Mailpit. When running the backend directly on your machine, an authenticated SMTP server can be configured with credentials stored only in your local `.env`.
- If the SMTP server requires authentication, configure `SMTP_USERNAME` and `EMAIL_PASSWORD` locally and enable `SMTP_AUTH`; these are optional and are not needed for the supplied Mailpit service.

The committed `.env.example` intentionally leaves required secrets blank. Do not start the app until you have set them. Never commit `.env`, real SMTP credentials, database passwords, or JWT secrets.

| Variable | Required | Purpose |
| --- | --- | --- |
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | Yes | PostgreSQL account used by the app and Compose database. |
| `APP_JWT_SECRET` | Yes | HS256 signing key; at least 32 UTF-8 bytes. |
| `APP_INITIAL_ADMIN_EMAIL`, `APP_INITIAL_ADMIN_PASSWORD` | First bootstrap only | Replaces the locked legacy seed credentials once. Set both or leave both blank; existing customized administrator credentials are not overwritten. |
| `SPRING_PROFILES_ACTIVE` | Optional Flyway demo | Set `demo` to load the 15 confirmed accounts and related records from `seed/`. Keep it enabled for that database. |
| `APP_PUBLIC_BASE_URL` | No | Base URL used in verification links; defaults to `http://localhost:8080`. |
| `SENDING_EMAIL` | No | Verification-email sender; defaults to a local test address. |
| `SMTP_HOST`, `SMTP_PORT` | No | SMTP connection; local defaults are `localhost` and `1025`. Compose points the app to Mailpit. |
| `SMTP_AUTH`, `SMTP_SSL`, `SMTP_STARTTLS` | No | SMTP transport options; defaults are disabled for local Mailpit. |
| `SMTP_USERNAME`, `EMAIL_PASSWORD` | Only for authenticated SMTP | Optional SMTP credentials. Add them only to the local `.env`, never to source control. |
| `APP_COOKIE_SECURE`, `APP_ALLOWED_ORIGINS` | No | Cookie HTTPS behavior and allowed frontend origins; see [application.yml](src/main/resources/application.yml) for defaults. |

The local application reads these optional settings from `.env`. Docker Compose intentionally routes mail to Mailpit and relies on the application defaults for cookie security and allowed origins; it does not forward external SMTP credentials. For local HTTP development, the default cookie setting is not secure-only; use HTTPS and secure cookie settings in a real deployment.

## Database setup

Flyway applies the existing migrations from `src/main/resources/db/migration`, including V10, which locks the unchanged legacy administrator seed without editing an already-applied migration. The optional `demo` profile also loads `seed/V11__seed_demo_data.sql`. Maven packages SQL from the root `seed/` directory into the JAR; this works both locally and in the supplied Docker build without mounting external seed files. The application uses Hibernate schema validation rather than automatic schema creation. PostgreSQL 17 is required by the supplied Compose configuration.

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

### Load the Flyway demo dataset

Set the following in the local `.env`, then start the backend normally using either of the commands above:

```dotenv
SPRING_PROFILES_ACTIVE=demo
```

Docker Compose forwards this setting to the backend. For an IDE, keep the project root as its working directory, or explicitly select the `demo` profile. No Node.js command or Mailpit verification is required for this dataset: **all 15 demo accounts already have confirmed email addresses**. Addresses are fictional and cannot receive real mail. Authentication still uses the regular login API and JWT cookie.

Flyway applies [V11__seed_demo_data.sql](seed/V11__seed_demo_data.sql) once per database, after V1–V10. Keep the `demo` profile enabled on this database on later starts so Flyway can still validate the recorded migration. Use a separate database without the profile when demo data is unwanted. Future schema migrations must use versions higher than V11 across both locations. Applied migrations must not be edited.

The migration adds these records alongside existing data; the separately managed administrator is not one of the 15 accounts. It never resets existing users' passwords or deletes existing records. If any listed email or nickname already exists before V11, the migration fails with an account-collision error instead of overwriting that account.

### Demo users and passwords

**Password for every account below: `Fit!8rK2mP`**. These are intentionally public local demonstration credentials. Passwords are stored as BCrypt hashes in the database. Enable the `demo` profile only for a local demonstration database.

| Role | Name | Email / login | Nickname |
| --- | --- | --- | --- |
| TRAINER — Yoga | Аида Серик | aida.serik@demo.gym.test | demo_aida |
| TRAINER — Strength training | Данияр Аскар | daniyar.askar@demo.gym.test | demo_daniyar |
| TRAINER — Pilates | Арина Волкова | arina.volkova@demo.gym.test | demo_arina |
| TRAINER — Boxing | Тимур Сапар | timur.sapar@demo.gym.test | demo_timur |
| TRAINER — Stretching | Мадина Орал | madina.oral@demo.gym.test | demo_madina |
| TRAINER — Functional training | Руслан Ким | ruslan.kim@demo.gym.test | demo_ruslan |
| TRAINER — Dance fitness | Алия Нур | aliya.nur@demo.gym.test | demo_aliya |
| STUDENT | Алмас Болат | almas.bolat@demo.gym.test | demo_almas |
| STUDENT | Дана Омар | dana.omar@demo.gym.test | demo_dana |
| STUDENT | Мирас Есен | miras.esen@demo.gym.test | demo_miras |
| STUDENT | София Ли | sofia.lee@demo.gym.test | demo_sofia |
| STUDENT | Арман Толеу | arman.toleu@demo.gym.test | demo_arman |
| STUDENT | Камила Садык | kamila.sadyk@demo.gym.test | demo_kamila |
| STUDENT | Нурлан Абиль | nurlan.abil@demo.gym.test | demo_nurlan |
| STUDENT | Ева Мороз | eva.moroz@demo.gym.test | demo_eva |

Example login for a student (`POST /api/v1/auth/login`):

```json
{"email":"almas.bolat@demo.gym.test","password":"Fit!8rK2mP"}
```

Expected response: `200` with the verified `STUDENT` profile and a `jwt_token` cookie. Use the included Postman collection or another API client with [contracts.md](contracts.md).

### Included demo records

| Records | Initial dataset |
| --- | --- |
| Trainings | 49: each trainer has 4 completed and 3 upcoming sessions, with RU/KK/EN title, description and location |
| Schedule and capacity | Upcoming sessions on days +2, +5 and +8; one hour per session, 8–12 places, 4 confirmed bookings each |
| Bookings | 196: 112 historical and 84 upcoming; 98 paid by wallet and 98 by subscription |
| Attendance | Completed sessions have 3 PRESENT and 1 ABSENT; upcoming bookings are NOT_MARKED |
| Wallets | Each student starts with a recorded 100,000 ₸ top-up, then purchases/bookings are deducted; each trainer initially has 42,000 ₸ earned from completed sessions |
| Subscription offers | 14: each trainer offers 4 visits / 6,000 ₸ / 30 days and 8 visits / 10,000 ₸ / 45 days |
| Purchased subscriptions | 14 eight-visit packages; each initially has 1 remaining visit and expires on day +22 |
| Public trainer reviews | 28, with varied ratings of 3–5 |
| Closed training feedback | 84, only from PRESENT students on completed sessions |
| Stars | 3 earned stars for each of the 28 student/trainer pairs, available through the trainer-specific rewards API |

All days are relative to the first execution of V11, anchored to midnight UTC. Restarting the app does not duplicate records, replenish balances or move dates forward. As time passes, upcoming sessions and subscriptions naturally become past/expired. Wallet-paid places cost 4,000 ₸; each subscription visit allocates 1,250 ₸. Funds for upcoming bookings remain reserved; completed sessions are settled even for absentees, matching the current services. Existing global legacy rewards are not populated; no purchased discounts are added.

For a manual check, log in as `almas.bolat@demo.gym.test`, open `GET /api/v1/bookings/my` and `GET /api/v1/subscriptions/my`, then log in as `aida.serik@demo.gym.test` and open `GET /api/v1/trainings/my-published`. Both histories and future bookings should be present immediately after migration.

The existing V2 migration inserts a legacy administrator record. V10 changes only that record when its original hash is still unchanged. At startup, set both `APP_INITIAL_ADMIN_EMAIL` and `APP_INITIAL_ADMIN_PASSWORD` to initialize it. If both are omitted, the account remains locked and startup continues; if only one is set, startup reports a configuration error. Custom administrator credentials are not overwritten. Never deploy a local demo password as-is.

## Tests

Run the existing unit-test suite from the repository root:

```sh
mvn test
```

The unit tests are intended to run without starting the application, Docker, or PostgreSQL.

No frontend or end-to-end UI test suite is included.

## Security notes

- The team identifies the historical `.env.example` values as public, demo-only examples, not production credentials. The current example leaves secret fields blank.
- Historical commit `34d47c979a1d8d88c5b0f2a2809b2a816656776a` contains those demo values. They also matched the local `.env` during the 2026-11-30 audit, so they function as shared demo credentials when that configuration is used. Generate private values for any deployment requiring private credentials; the audit did not establish exposure of production credentials.
- The legacy administrator was inserted by `V2__seed_admin.sql`. `V10__secure_legacy_admin_bootstrap.sql` locks the unchanged seeded credential and the application bootstraps a replacement from environment settings. Keep applied migrations unchanged. Git operations remain the team's responsibility.
- Keep `.env` untracked. The optional `SPRING_PROFILES_ACTIVE=demo` setting enables the public fictional accounts documented above; administrator bootstrap uses `APP_INITIAL_ADMIN_EMAIL` and `APP_INITIAL_ADMIN_PASSWORD`.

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
