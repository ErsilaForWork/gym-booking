# Demonstration data

The dependency-free [`demo-seed.mjs`](demo-seed.mjs) script creates fictional demo users and records through the existing API. It does not write directly to PostgreSQL or insert passwords into the repository.

## Requirements and local configuration

1. Use an isolated local database, start the services as described in the root [README](../README.md), and configure the local `.env`. Do not overwrite an existing `.env`; add any missing keys from `.env.example`.
2. Set `APP_INITIAL_ADMIN_EMAIL` and `APP_INITIAL_ADMIN_PASSWORD` in `.env` before the application starts. The V10 migration locks the legacy seeded administrator only if its old hash is unchanged; the app initializes that account from these environment values at startup. If both values are omitted, the account remains locked. If only one value is provided, startup reports a configuration error. Existing customized admin credentials are not overwritten.
3. Keep the example `.test` emails or replace them with other fictional addresses. Choose local passwords for `DEMO_TRAINER_PASSWORD` and `DEMO_STUDENT_PASSWORD`; do not commit them. Passwords must satisfy the application's password policy.
4. Ensure `.env` contains:

```dotenv
DEMO_API_URL=http://localhost:8080
DEMO_TRAINER_EMAIL=trainer.demo@example.test
DEMO_TRAINER_PASSWORD=<local-only-password>
DEMO_STUDENT_EMAIL=student.demo@example.test
DEMO_STUDENT_PASSWORD=<local-only-password>
```

The actual `.env` file is ignored by Git. Do not copy real user or production details into it.

## Load the data

The first run registers the trainer and student through `POST /api/v1/auth/register`. Open Mailpit at `http://127.0.0.1:8025` and verify each fictional account. Then rerun the script:

```sh
node --env-file=.env seed/demo-seed.mjs
```

The script signs in using the configured passwords and the application's JWT cookie. It creates or reuses:

- One verified demo trainer and one verified demo student.
- One date-labelled future training with RU/KK/EN title, description, and location.
- Two active subscription plans (4-session and 8-session).
- A local wallet top-up if needed, one 8-session subscription, and a booking that uses it.
- One fictional trainer review from the student.

The administrator is managed separately by the migration and environment-driven bootstrap described above. Registration does not permit the `ADMIN` role.

## Repeatability and review

The script looks up existing accounts by signing in, checks for existing plans, subscriptions, bookings, and reviews, and uses deterministic daily request IDs for wallet and subscription operations. It creates a training title for the current UTC date; running it again that day reuses the same bookable training or reports that it is no longer bookable instead of duplicating it. Seed accounts must be verified before protected records can be created.

The trainer review is independent of session attendance. Training feedback is a separate feature and requires a completed training plus a confirmed booking marked `PRESENT`. To demonstrate feedback, let the scheduled demo session reach its end time, then as the trainer call:

1. `GET /api/v1/trainings/{trainingId}/attendees`
2. `PATCH /api/v1/trainings/{trainingId}/attendees/{bookingId}/attendance` with `{"attendance":"PRESENT"}`
3. `PATCH /api/v1/trainings/{trainingId}/complete`
4. As the student, `POST /api/v1/trainings/{trainingId}/feedbacks` with a fictional rating and text.

For assessment evidence, inspect the training catalog, `/api/v1/subscription-plans`, `/api/v1/subscriptions/my`, `/api/v1/bookings/my`, and `/api/v1/trainers/{trainerId}/reviews`. The [API contracts](../contracts.md) describe the request and response shapes.

## Tests and safety

Run the seed helper tests without starting the app:

```sh
node --test seed/demo-seed.test.mjs
```

Never run the seeder against a production, shared, or valuable database. It makes real API writes to the configured server. Do not delete the Compose database volume as part of routine cleanup; use only the repository owner's approved reset procedure for a disposable local environment.
