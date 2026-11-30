# Editable diagram sources

The Markdown documents in `docs/` contain readable diagram previews. Editable source files are kept here:

- [Use cases](use-cases.puml) — PlantUML
- [ER model](er-model.mmd) — Mermaid
- [Architecture](architecture.mmd) — Mermaid

No PNG/SVG renderer was available in the preparation environment, so no rendered images are committed. To create SVGs locally:

```sh
plantuml -tsvg docs/diagrams/use-cases.puml
npx --yes @mermaid-js/mermaid-cli -i docs/diagrams/er-model.mmd -o docs/diagrams/er-model.svg
npx --yes @mermaid-js/mermaid-cli -i docs/diagrams/architecture.mmd -o docs/diagrams/architecture.svg
```

The Mermaid CLI command uses `npx` and does not add a package to this project's dependency manifest. Review the rendered diagrams against the current controllers and Flyway migrations before including them in the report.
