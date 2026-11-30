# Architecture

```mermaid
flowchart LR
    UI["Frontend / browser<br/>External integration boundary<br/>Not included in this repository"]
    APIClient["Postman or another API client<br/>Development / demo"]
    subgraph Backend["Gym Booking System — Spring Boot monolith"]
        Controllers["REST controllers<br/>/api/v1"]
        Security["Spring Security<br/>JWT in HTTP cookie<br/>role checks"]
        Services["Application services<br/>transactions and business rules"]
        Repositories["Spring Data JPA repositories"]
        Migrations["Flyway migrations"]
        Mailer["Spring Mail"]
        AdminBootstrap["One-time administrator bootstrap<br/>Environment configuration"]
        Wallet["Internal wallet and payment ledger<br/>No external payment gateway"]
        Security --> Controllers
        Security --> Repositories
        Controllers --> Services
        Services --> Repositories
        Services --> Wallet
        Migrations --> Database
        Services --> Mailer
        AdminBootstrap --> Repositories
    end
    Database[("PostgreSQL 17<br/>users, training, booking,<br/>wallet, reward, subscription data")]
    SMTP["SMTP server<br/>Mailpit in local Compose"]
    UI -. "HTTP API / cookie auth" .-> Security
    APIClient --> Security
    Repositories --> Database
    Mailer --> SMTP
```

The browser/frontend is an external integration boundary, not a component supplied by this repository. Requests use the `/api/v1` REST API; JWT authentication is carried in the `jwt_token` cookie and authorization is role-based. Flyway manages the PostgreSQL schema. Spring Mail sends verification messages; Docker Compose uses Mailpit for local capture. Booking and subscription payments use the application's wallet/ledger; there is no external payment gateway.

Editable source: [architecture.mmd](diagrams/architecture.mmd). Local SVG render instructions are in [diagrams/README.md](diagrams/README.md).
