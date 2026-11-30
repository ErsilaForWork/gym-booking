# SWOT analysis

## Strengths

- Existing APIs cover authentication, trainer catalog and search, training publication, booking, attendance, feedback, reviews, subscriptions, and administrator operations.
- Server-side authorization distinguishes student, trainer, and administrator roles.
- Flyway migrations define database constraints for booking capacity, uniqueness, roles, and payment/subscription states.
- Unit tests cover several high-risk workflows, including booking payments, concurrency, localization, subscriptions, and access control.

## Weaknesses

- This repository contains a backend only; no student, trainer, or administrator user interface is included.
- Payment is an internal wallet/ledger simulation; there is no external payment provider integration.
- Localization is implemented for training content, not a complete localized frontend or a demonstrated localization of all API messages.
- A fixed administrator account is inserted by an existing migration. A new migration locks the unchanged legacy seed, and startup can initialize it from environment settings; this path still needs a successful Java build/test and owner review.
- The `.env.example` previously contained credential-like values. This task replaces them, but the history remains and requires owner-coordinated remediation.

## Opportunities

- Build a frontend against the existing API and add end-to-end usability validation.
- Add a real payment provider only after selecting the provider and handling its webhook, failure, and reconciliation requirements.
- Expand the trainer catalog filters and expose them in the frontend.
- Further harden first-administrator provisioning and deployment secret management after owner review and runtime validation.

## Threats

- Previously committed secrets or fixed demonstration credentials may be reused outside local development.
- Misconfigured JWT, database, SMTP, or CORS settings could expose accounts or personal data.
- A user interface that does not correctly handle cookie-based authentication, email verification, or API errors can make otherwise working APIs unusable.
- External email and database availability affect registration and service startup; the current local Compose setup is not a production availability plan.
- Commercial gym-management products already offer broader, integrated feature sets; competitive claims should be validated rather than assumed.
