# AI usage declaration

This file records AI assistance visible in the current assessment-preparation task. It does not claim that a team member reviewed or accepted the generated material.

| AI tool | Task | What AI generated or suggested | What the developer checked | What the developer changed |
| --- | --- | --- | --- | --- |
| Copilot SDK in VS Code | Inspect the existing backend, tests, migrations, configuration, and public commit evidence; prepare assessment documentation and safer local administrator/demo-data setup. | Drafted assessment documents and diagram sources; added tests and code for one-time environment-driven admin initialization; added a dependency-free API seeder and focused Node tests. | No independent human review is evidenced. AI-run checks: Node seed-helper tests passed (2/2), seed-script syntax and Postman JSON parsed, and relative documentation links resolved. `mvn test` could not start because Maven is unavailable; the installed Java 21 is below the project's Java 25 requirement. | The worktree was changed by the AI assistant during this task. No team-member edits or approvals are evidenced yet; list those here if a team member makes them. |

## Previous and other team usage

- Previous AI use by this developer: TODO — list tool, task, generated content, and human verification.
- AI use by other team members: TODO — each team member should add their own evidence.
- Do not mark an item as manually verified until the person who performed that check records it. Record the tool/version, date, exact contribution, and evidence checked.
