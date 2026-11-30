# Group report materials

## Assessment details

- Group number: 12
- Group name: Gym Booking
- Team number: 12
- Lecture: Monday, 16:00–19:00 (confirm the applicable timezone with the instructor if needed).
- Project: Gym Booking System

## Report evidence

| Report section | Prepared evidence |
| --- | --- |
| Aim and measurable objectives | [aim-and-objectives.md](aim-and-objectives.md) |
| Competitors and SWOT | [competitor-analysis.md](competitor-analysis.md), [swot-analysis.md](swot-analysis.md) |
| Use cases, entities, and system architecture | [use-case-diagram.md](use-case-diagram.md), [er-diagram.md](er-diagram.md), [architecture-diagram.md](architecture-diagram.md), editable sources in [diagrams/](diagrams/) |
| Actual system progress | [End-term readiness checklist](endterm-checklist.md) and the root [README](../README.md) |
| Demonstration records | [Demo setup, accounts, and passwords](../README.md#demo-access), [Flyway demo migration](../seed/V11__seed_demo_data.sql) |
| Individual commit evidence | [individual-contribution-evidence.md](individual-contribution-evidence.md) |
| AI assistance | [AI_USAGE.md](../AI_USAGE.md) |

## Team contribution information

The team confirmed all five student IDs, current GitHub accounts, and contributions in the root [README](../README.md). Contributions include frontend work outside this backend repository. Historical commit authorship is recorded separately in [individual-contribution-evidence.md](individual-contribution-evidence.md); a historical username must not be silently replaced with a current account. Confirm personal commit evidence in the relevant backend/frontend repositories for every member.

## Before submission

- Confirm lecture details and attach personal commit evidence for all five members, including frontend contributions.
- Render and review diagrams if the report needs image files.
- Attach the unit-test result: the 2026-11-30 audit run passed all 262 backend tests. Rerun after any code changes.
- Load the demo dataset by setting `SPRING_PROFILES_ACTIVE=demo` in the local `.env` before starting the backend as described in [README](../README.md#demo-access). Flyway applies V11 once, creating 15 confirmed accounts (7 trainers and 8 students) and their related records. Keep the profile enabled on subsequent starts of that database. Use these accounts to demonstrate the backend APIs; frontend screens must be supplied by the frontend team.
- Have the repository owner review the V10 administrator bootstrap and keep public demo credentials separate from private deployment credentials.
- Record only checks actually performed by each team member.
