# AI usage declaration

The team reports using ChatGPT, Codex, and Gemini as AI agents during requirements analysis, implementation, and review. The workflow below describes their combined use; the team has not attributed every individual change to a particular tool.

| Stage | AI tools used across the workflow | AI assistance | Team checks and changes |
| --- | --- | --- | --- |
| Requirements and business rules | ChatGPT, Codex, Gemini | An agent helped collect requirements, explain workflows, and identify unclear business behavior. | The team discussed the proposed behavior, clarified requirements, and corrected parts of the business logic before implementation. |
| Implementation prompt | ChatGPT, Codex, Gemini | An agent converted the agreed requirements into a prompt for an implementation agent. | The agreed business requirements defined the implementation scope. |
| Code and unit tests | ChatGPT, Codex, Gemini | An implementation agent wrote code under the repository's `AGENTS.md` rules, including unit tests and existing architecture constraints. | The team reports reviewing the generated code before pushing changes to the repository. No claim of a particular manual code edit or complete runtime verification is made without specific evidence. |
| Repository assessment and documentation | ChatGPT / Codex agent | Inspected documentation, code, migration definitions, public commit evidence, and demo configuration; updated team details and this declaration from the team's corrections. | Student IDs, current GitHub accounts, contribution descriptions, group details, and the development workflow were supplied by the team. These documentation updates have not yet received a separate team review. |

## Automated verification

- On 2026-11-30, the audit agent ran the backend unit suite with JDK 25.0.2 and Maven bundled with IntelliJ: **262 tests passed; 0 failures, 0 errors, 0 skipped**.
- Demo data is now supplied by [Flyway migration V11](seed/V11__seed_demo_data.sql) under the `demo` profile; see [demo access instructions](README.md#demo-access). Earlier JavaScript seed tooling and its tests have been removed; their historical check results do not validate the current demo migration.
- These were automated checks. They do not prove that the application, database migrations, demo dataset loading, or frontend demonstration were manually verified. The audit did not start the application, database, or Docker Compose.
- The repository's commit evidence is summarized in [docs/individual-contribution-evidence.md](docs/individual-contribution-evidence.md). Team review described above is reported by the team; it is distinct from agent-run checks.
