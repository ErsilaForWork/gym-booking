# End-term readiness checklist

Statuses describe repository evidence, not grades. “Completed” means the requested artifact or backend capability is present; it does not mean a frontend demo or instructor acceptance has been verified.

## Team — 10 points

### Project documents — 3 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| Aim and objectives | Completed | [aim-and-objectives.md](aim-and-objectives.md) | Team review wording and confirm target-user scope. |
| Competitor analysis and SWOT | Partially completed | [competitor-analysis.md](competitor-analysis.md), [swot-analysis.md](swot-analysis.md) | Recheck competitor pages, pricing, local availability, and evidence for limitations before submission. |
| Use-case and ER diagrams | Partially completed | [use-case-diagram.md](use-case-diagram.md), [er-diagram.md](er-diagram.md), editable sources in [diagrams/](diagrams/) | Have a team member render/review the source; keep schema synchronized with any later migration. No local PNG/SVG renderer was available during this task. |

### System progress — 4 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| Five or more functions | Completed (backend APIs) | [README.md](../README.md), [`contracts.md`](../contracts.md), controllers and unit tests under `src/test/java` | Demonstrate the API flows; frontend completion is not evidenced in this repository. |
| Multi-language support | Partially completed | `TrainingLanguage`, localized training DTOs, Flyway V6, `TrainingLocalizationTest` | Build and demonstrate localized frontend screens; current evidence is backend training content in RU/KK/EN. |
| Search | Partially completed | `GET /api/v1/trainers` supports `search` and `minRating`; [TrainerCatalogServiceTest](../src/test/java/com/gymbooking/training/service/TrainerCatalogServiceTest.java) | Add and demonstrate frontend search/filter controls. |
| Admin panel | Partially completed | `GET /api/v1/admin/users`, `DELETE /api/v1/admin/trainings/{id}`, admin role checks, V10 legacy-admin lock and environment bootstrap | Demonstrate an admin UI from the frontend project and have the repository owner review the bootstrap/migration before submission. Backend unit tests passed in the audit. |

### Engineering quality — 3 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| README and run instructions | Completed | [README.md](../README.md), [compose.yaml](../compose.yaml), [Dockerfile](../Dockerfile) | Team member should test documented setup on the assessment machine. |
| Clean structure, no secrets, seed data, `.env.example` | Partially completed | [`.gitignore`](../.gitignore), [`.env.example`](../.env.example), [V10 migration](../src/main/resources/db/migration/V10__secure_legacy_admin_bootstrap.sql), [Flyway demo migration](../seed/V11__seed_demo_data.sql), [demo access instructions](../README.md#demo-access), [demo profile configuration](../src/main/resources/application-demo.yml) | Confirm the local administrator bootstrap and demo migration on an isolated database with `SPRING_PROFILES_ACTIVE=demo`; keep the profile enabled on later starts of that database. The team classifies historical example values as public demo-only credentials; the current example leaves secret fields blank. Keep private deployment credentials out of the repository. |
| Honest and specific `AI_USAGE.md` | Completed (team declaration) | [AI_USAGE.md](../AI_USAGE.md) records ChatGPT, Codex, Gemini, requirements/prompt/code workflow, team-reported review, business-rule corrections, and automated checks | Review the declaration and attach any individual examples required by the report template. |

## Individual — 5 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| Individual report: role and evidence, two explained code pieces, AI usage and verification | Missing (individual report not supplied) | [individual-contribution-evidence.md](individual-contribution-evidence.md), [AI_USAGE.md](../AI_USAGE.md) | The identified report student must write the report, explain two code sections, attach commit/test evidence, and record actual human verification. |
| Personal GitHub commits and contribution evidence | Partially completed | [individual-contribution-evidence.md](individual-contribution-evidence.md) | Match the reporting student's GitHub account and ID to their own commits. Do not claim commits by another username. |

## Verification before submission

- DONE (audit agent, 2026-11-30): backend unit tests passed with JDK 25.0.2 and Maven: 262 tests, 0 failures, 0 errors, 0 skipped. Rerun after code changes.
- TODO: A team member follows README startup and demo instructions on a clean local setup.
- Team clarification: historical example values are public demo-only values. They matched the local `.env` during the audit; keep them separate from private deployment credentials. Any history changes remain the owner's responsibility.
- TODO: Render and review diagrams if the report needs image files.
- DONE (team declaration): README contains group 12 / Gym Booking, team 12, all five student IDs, current accounts, and contributions. Personal commit evidence still needs to cover every member across the relevant repositories.
