# Gym Booking System

Учебный монолит на Java 25, Spring Boot 4.1.2, Spring Data JPA, PostgreSQL 17 и Flyway. Spring MVC принимает HTTP-запросы, Spring Security проверяет JWT и роли, сервисы задают границы транзакций, Hibernate сохраняет сущности.

Модуль `auth` отвечает за пользователей, JWT и письма. В `training` находятся тренировки, записи и маршруты администратора. В каждом модуле `config` содержит настройки Spring, `controller` принимает HTTP-запросы, `dto` описывает их тела, `service` выполняет бизнес-операции, `repository` содержит интерфейсы Spring Data JPA, `mapper` преобразует сущности в модели ответов, а `model` описывает данные модуля. В `common` находятся общие форматы ответов, обработка ошибок, пагинация и логирование.

Flyway применяет миграции из `src/main/resources/db/migration`, включая частичные уникальные индексы PostgreSQL и начальную учётную запись администратора. После миграций Hibernate проверяет соответствие сущностей схеме. Операции бронирования используют пессимистическую блокировку через `@Lock`, а списки используют пагинацию Spring Data.

## Запуск

Запустите `docker compose up --build` из корня проекта. API доступен по адресу `http://localhost:8080/api/v1`. Для подтверждения почты откройте Mailpit по адресу `http://localhost:8025`, выберите письмо и перейдите по ссылке. Вход администратора — `admin@admin.com` / `adminadmin`. База данных `gym_booking`, пользователь и пароль — `user` / `user`.

Для запуска JVM с хоста можно поднять только зависимости командой `docker compose up -d db mailpit` и выполнить `mvn spring-boot:run` с JDK 25. Для другого окружения задайте `APP_JWT_SECRET` (строка от 32 байт), `APP_PUBLIC_BASE_URL`, `APP_COOKIE_SECURE=true` для HTTPS, `APP_ALLOWED_ORIGINS` (список доверенных адресов фронтенда через запятую), `APP_MAIL_FROM`, параметры `SPRING_MAIL_*` и `SPRING_DATASOURCE_*`. Docker Compose задаёт собственный учебный JWT-секрет. В конфигурации для запуска с хоста задайте `APP_JWT_SECRET` самостоятельно.

## Модель данных

```mermaid
erDiagram
    users ||--o| email_verifications : confirms
    users ||--o{ trainings : publishes
    users ||--o{ bookings : books
    trainings ||--o{ bookings : receives
```

| Таблица | Столбцы и ограничения |
| --- | --- |
| `users` | `id BIGSERIAL PK`, `email VARCHAR(255) UNIQUE` в нижнем регистре, `password_hash VARCHAR(255)`, `first_name`, `last_name`, `nick_name VARCHAR(100)`, `role VARCHAR(20)`, `is_verified BOOLEAN DEFAULT FALSE`, `created_at`, `updated_at TIMESTAMPTZ`. Роли в БД — `ROLE_ADMIN`, `ROLE_TRAINER`, `ROLE_STUDENT`. Частичный уникальный индекс ограничивает число администраторов одним. |
| `email_verifications` | `id BIGSERIAL PK`, `user_id BIGINT UNIQUE FK users`, `token VARCHAR(64) UNIQUE` (SHA-256 в hex), `expires_at`, `created_at TIMESTAMPTZ`. Одна действующая ссылка на пользователя. |
| `trainings` | `id BIGSERIAL PK`, `trainer_id BIGINT FK users`, `title VARCHAR(150)`, `description TEXT NULL`, `location VARCHAR(255)`, `start_time`, `end_time TIMESTAMPTZ`, `max_capacity INT > 0`, `booked_count INT DEFAULT 0` в диапазоне от 0 до вместимости, `status VARCHAR(20) DEFAULT OPEN` со значениями `OPEN`, `CANCELLED`, `COMPLETED`, `created_at`, `updated_at TIMESTAMPTZ`. Конец позже начала. Индексы по тренеру и времени начала. |
| `bookings` | `id BIGSERIAL PK`, `training_id BIGINT FK trainings`, `student_id BIGINT FK users`, `status VARCHAR(20) DEFAULT CONFIRMED` со значениями `CONFIRMED`, `CANCELLED`, `created_at`, `updated_at TIMESTAMPTZ`. Частичный уникальный индекс на `(training_id, student_id)` для `CONFIRMED`. Индексы по студенту и тренировке. |

Все внешние ключи используют `ON DELETE CASCADE`. Все поля обязательны, кроме описания тренировки. Уникальные ограничения уже создают индексы для email и хеша токена. Для уникальности активных записей используется частичный индекс PostgreSQL. Flyway создаёт администратора с BCrypt-хешем и подтверждённой почтой. Тип пользователя проверяется на уровне API. [Ограничения PostgreSQL 17](https://www.postgresql.org/docs/17/ddl-constraints.html)

## API

Запросы и ответы, права доступа, коды ошибок и пограничные сценарии описаны в [contracts.md](contracts.md).

## Логирование

Сервисы и контроллеры пишут сообщения на английском через SLF4J. Сервисы фиксируют ход операции прямо в транзакционном методе, поэтому запись о подготовленном изменении может предшествовать фиксации в БД. Письма ставятся в очередь после успешной фиксации через `@TransactionalEventListener`. Сбой фоновой отправки содержит ID пользователя и тип ошибки. Для диагностики отказов и ответов 4xx задайте `LOGGING_LEVEL_COM_GYMBOOKING=DEBUG`. При ошибке 500 ищите в журнале идентификатор из ответа. Запись включает маршрут, тип первопричины и место сбоя в коде. Пароли, JWT, email, ссылки подтверждения и содержимое запросов в журналы приложения не записываются.

Бизнес-исключения наследуются от `BusinessException` через тип соответствующего HTTP-статуса. Например, `EntityNotFoundException` наследуется от `NotFoundException`. `GlobalExceptionHandler` преобразует их и ошибки валидации Spring в общий формат API.
