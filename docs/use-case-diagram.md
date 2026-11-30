# Use-case diagram

The solid use cases represent backend functionality found in the current controllers, security configuration, and services. The dashed use case is a planned presentation-layer task, not an implemented screen. Users can currently exercise the backend through an API client; this repository does not contain a frontend.

```plantuml
@startuml
left to right direction

actor Student
actor Trainer
actor Administrator
actor "SMTP mail service" as Mail

rectangle "Gym Booking System backend API" {
  usecase "Register, verify email,\nand sign in" as UCAuth
  usecase "Search trainer catalog\nand view profiles" as UCCatalog
  usecase "Browse multilingual\ntraining sessions" as UCLanguage
  usecase "Book or cancel\na training session" as UCBooking
  usecase "Purchase and view\na subscription" as UCSubscription
  usecase "Publish sessions and\nmanage attendance" as UCTraining
  usecase "Create subscription plans" as UCPlans
  usecase "Write trainer reviews\nand session feedback" as UCFeedback
  usecase "List users and delete\ntraining records" as UCAdmin
  usecase "Build role-based\nweb screens" as UCFrontend
}

Student --> UCAuth
Student --> UCCatalog
Student --> UCLanguage
Student --> UCBooking
Student --> UCSubscription
Student --> UCFeedback
Trainer --> UCAuth
Trainer --> UCTraining
Trainer --> UCPlans
Trainer --> UCFeedback
Administrator --> UCAdmin
Mail --> UCAuth

UCFrontend ..> UCAuth : planned UI
UCFrontend ..> UCCatalog : planned UI
UCFrontend ..> UCBooking : planned UI
UCFrontend ..> UCAdmin : planned UI

note bottom of UCFrontend
Planned frontend screens only.
The API use cases above are implemented;
the frontend itself is not in this repository.
end note
@enduml
```

The administrator use case is limited to the implemented `GET /api/v1/admin/users` and `DELETE /api/v1/admin/trainings/{id}` endpoints. It is not a complete administration panel.

Editable PlantUML source: [use-cases.puml](diagrams/use-cases.puml). Local SVG render instructions are in [diagrams/README.md](diagrams/README.md).
