# Entity-relationship diagram

The diagram follows the Flyway schema in `src/main/resources/db/migration/V1__create_booking_schema.sql` through `V9__preserve_subscription_usage_and_allocation.sql`. It includes tables present in those migrations; it does not add assumed product entities.

```mermaid
erDiagram
    USERS {
        BIGINT id PK
        VARCHAR email UK
        VARCHAR role
        BOOLEAN is_verified
    }
    EMAIL_VERIFICATIONS {
        BIGINT id PK
        BIGINT user_id FK,UK
        VARCHAR token UK
    }
    TRAININGS {
        BIGINT id PK
        BIGINT trainer_id FK
        VARCHAR title
        VARCHAR title_kk
        VARCHAR title_en
        NUMERIC price
    }
    BOOKINGS {
        BIGINT id PK
        BIGINT training_id FK
        BIGINT student_id FK
        BIGINT subscription_id FK
        BIGINT discount_purchase_id FK
        VARCHAR status
    }
    TRAINING_FEEDBACKS {
        BIGINT id PK
        BIGINT training_id FK
        BIGINT student_id FK
        SMALLINT rating
    }
    TRAINER_REVIEWS {
        BIGINT id PK
        BIGINT trainer_id FK
        BIGINT student_id FK
        SMALLINT rating
    }
    REWARD_BALANCES {
        BIGINT student_id PK,FK
        BIGINT stars
    }
    REWARD_PURCHASES {
        BIGINT id PK
        BIGINT student_id FK
        UUID request_id
    }
    TRAINER_REWARD_BALANCES {
        BIGINT id PK
        BIGINT student_id FK
        BIGINT trainer_id FK
        BIGINT stars
    }
    TRAINER_DISCOUNTS {
        BIGINT id PK
        BIGINT student_id FK
        BIGINT trainer_id FK
        UUID request_id
    }
    WALLETS {
        BIGINT user_id PK, FK
        NUMERIC balance
    }
    WALLET_OPERATIONS {
        BIGINT id PK
        BIGINT user_id FK
        UUID request_id
        VARCHAR kind
    }
    BOOKING_PAYMENTS {
        BIGINT id PK
        BIGINT booking_id FK, UK "nullable after booking deletion"
        BIGINT training_id "snapshot, no FK"
        BIGINT trainer_id FK
        BIGINT student_id FK
        BIGINT discount_purchase_id FK
        VARCHAR status
    }
    SUBSCRIPTION_PLANS {
        BIGINT id PK
        BIGINT trainer_id FK
        NUMERIC price
        INTEGER session_count
    }
    STUDENT_SUBSCRIPTIONS {
        BIGINT id PK
        BIGINT plan_id "no FK in migration"
        BIGINT student_id FK
        BIGINT trainer_id FK
        UUID request_id
    }
    SUBSCRIPTION_USAGES {
        BIGINT id PK
        BIGINT subscription_id FK
        BIGINT booking_id FK "nullable after booking deletion"
        BIGINT training_id "snapshot, no FK"
        BIGINT student_id FK
        BIGINT trainer_id FK
    }
    SUBSCRIPTION_PAYMENTS {
        BIGINT id PK
        BIGINT subscription_id FK
        BIGINT student_id FK
        BIGINT trainer_id FK
        BIGINT usage_id FK "nullable"
        VARCHAR payment_type
        VARCHAR status
    }

    USERS ||--o| EMAIL_VERIFICATIONS : verifies
    USERS ||--o{ TRAININGS : publishes
    USERS ||--o{ BOOKINGS : books_as_student
    TRAININGS ||--o{ BOOKINGS : receives
    STUDENT_SUBSCRIPTIONS o|--o{ BOOKINGS : may_pay_for
    TRAINER_DISCOUNTS o|--o{ BOOKINGS : discounts
    USERS ||--o{ TRAINING_FEEDBACKS : writes
    TRAININGS ||--o{ TRAINING_FEEDBACKS : receives
    USERS ||--o{ TRAINER_REVIEWS : student_writes
    USERS ||--o{ TRAINER_REVIEWS : trainer_receives
    USERS ||--o| REWARD_BALANCES : owns
    USERS ||--o{ REWARD_PURCHASES : makes
    USERS ||--o{ TRAINER_REWARD_BALANCES : student
    USERS ||--o{ TRAINER_REWARD_BALANCES : trainer
    USERS ||--o{ TRAINER_DISCOUNTS : student
    USERS ||--o{ TRAINER_DISCOUNTS : trainer
    USERS ||--o| WALLETS : owns
    USERS ||--o{ WALLET_OPERATIONS : makes
    BOOKINGS o|--o| BOOKING_PAYMENTS : payment_history
    USERS ||--o{ BOOKING_PAYMENTS : student_or_trainer
    TRAINER_DISCOUNTS o|--o{ BOOKING_PAYMENTS : discounts
    USERS ||--o{ SUBSCRIPTION_PLANS : creates
    USERS ||--o{ STUDENT_SUBSCRIPTIONS : student
    USERS ||--o{ STUDENT_SUBSCRIPTIONS : trainer
    STUDENT_SUBSCRIPTIONS ||--o{ SUBSCRIPTION_USAGES : tracks
    BOOKINGS o|--o| SUBSCRIPTION_USAGES : usage_booking
    USERS ||--o{ SUBSCRIPTION_USAGES : student_or_trainer
    STUDENT_SUBSCRIPTIONS ||--o{ SUBSCRIPTION_PAYMENTS : records
    SUBSCRIPTION_USAGES o|--o| SUBSCRIPTION_PAYMENTS : usage_payment
    USERS ||--o{ SUBSCRIPTION_PAYMENTS : student
    USERS ||--o{ SUBSCRIPTION_PAYMENTS : trainer
```

`student_subscriptions.plan_id` and the `training_id` snapshot columns are intentionally shown without relationships because the migrations do not declare foreign keys for them. `subscription_usages.booking_id` and `booking_payments.booking_id` become nullable so historical records can survive booking deletion. Role-specific user references point to rows in the shared `users` table. Unique constraints include one active booking per student/session, one feedback per student/session, one trainer review per student/trainer, and request-key constraints shown in the migrations.

Editable Mermaid source: [er-model.mmd](diagrams/er-model.mmd). Local SVG render instructions are in [diagrams/README.md](diagrams/README.md).
