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
| Admin panel | Partially completed | `GET /api/v1/admin/users`, `DELETE /api/v1/admin/trainings/{id}`, admin role checks, V10 legacy-admin lock and environment bootstrap | Build an admin UI and expand management functions. Run the Java unit suite and have the repository owner review the bootstrap/migration before submission. |

### Engineering quality — 3 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| README and run instructions | Completed | [README.md](../README.md), [compose.yaml](../compose.yaml), [Dockerfile](../Dockerfile) | Team member should test documented setup on the assessment machine. |
| Clean structure, no secrets, seed data, `.env.example` | Partially completed | [`.gitignore`](../.gitignore), [`.env.example`](../.env.example), [V10 migration](../src/main/resources/db/migration/V10__secure_legacy_admin_bootstrap.sql), [seed script](../seed/demo-seed.mjs), [seed/README.md](../seed/README.md) | Rotate any values used outside local development; coordinate history review with repository owner; confirm the local bootstrap and seed flow on an isolated environment. No demo passwords are committed. |
| Honest and specific `AI_USAGE.md` | Partially completed | [AI_USAGE.md](../AI_USAGE.md) | Each team member must fill their own previous/other AI usage and record any human review they actually performed. |

## Individual — 5 points

| Requirement | Status | Evidence | Remaining actions |
| --- | --- | --- | --- |
| Individual report: role and evidence, two explained code pieces, AI usage and verification | Missing (individual report not supplied) | [individual-contribution-evidence.md](individual-contribution-evidence.md), [AI_USAGE.md](../AI_USAGE.md) | The identified report student must write the report, explain two code sections, attach commit/test evidence, and record actual human verification. |
| Personal GitHub commits and contribution evidence | Partially completed | [individual-contribution-evidence.md](individual-contribution-evidence.md) | Match the reporting student's GitHub account and ID to their own commits. Do not claim commits by another username. |

## Verification before submission

- TODO: A team member with JDK 25 and Maven runs `mvn test` and records the fresh result; it was not runnable in the current environment.
- TODO: A team member follows README startup and demo instructions on a clean local setup.
- TODO: The owner coordinates rotation/remediation for any exposed historical secrets; do not rewrite Git history or force-push without owner approval.
- TODO: Render and review diagrams if the report needs image files.
- TODO: Complete missing student IDs, group name, usernames for unconfirmed members, and the two unverified contribution rows in the README.
