# Aim and objectives

## Problem statement

Students need a way to discover trainers and scheduled sessions, see session availability, and make bookings. Trainers need to publish sessions, manage attendance, and offer plans. A manually maintained schedule can make availability and booking status difficult to keep consistent. This project provides a backend API for those workflows.

## Target users

- Students who browse trainers and sessions, book training, and leave feedback.
- Trainers who publish sessions, create subscription plans, and manage attendees.
- Administrators who manage user visibility and remove training records.

## Aim

To provide a secure, role-based backend API that helps students and trainers manage gym training sessions and related bookings.

## Objectives

1. Provide registration, email verification, sign-in, and role-based access for students, trainers, and administrators.
2. Let verified users browse and search trainer profiles, and let trainers publish sessions with Russian, Kazakh, and English text.
3. Support session booking, cancellation, attendance, and session completion while enforcing capacity and booking constraints.
4. Provide backend APIs for wallet-based booking payments, trainer subscription plans, subscription purchases, reviews, and training feedback; clearly identify that no external payment gateway or frontend is included.
5. Keep the PostgreSQL schema under Flyway migrations and run the existing unit-test suite with Maven before submission.
