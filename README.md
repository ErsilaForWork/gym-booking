# Gym Booking System

Учебный монолит на Java 25, Spring Boot 4.1.2, Spring Data JPA, PostgreSQL 17 и Flyway. Spring MVC принимает HTTP-запросы, Spring Security проверяет JWT и роли, сервисы задают границы транзакций, Hibernate сохраняет сущности.

Модуль `auth` отвечает за пользователей, JWT и письма. В `training` находятся тренировки, брони, закрытые фидбеки, отзывы о тренерах и маршруты администратора. Модуль `rewards` хранит каталог скидок, баланс звёзд и покупки студентов. В каждом модуле `config` содержит настройки Spring, `controller` принимает HTTP-запросы, `dto` описывает их тела, `service` выполняет бизнес-операции, `repository` содержит интерфейсы Spring Data JPA, `mapper` преобразует сущности в модели ответов, а `model` описывает данные модуля. В `common` находятся общие форматы ответов, обработка ошибок, пагинация и логирование.

Flyway применяет миграции из `src/main/resources/db/migration`, включая частичные уникальные индексы PostgreSQL и начальную учётную запись администратора. После миграций Hibernate проверяет соответствие сущностей схеме. Операции бронирования используют пессимистическую блокировку через `@Lock`, а списки используют пагинацию Spring Data.

## Запуск

Скопируйте `.env.example` в `.env` и задайте пароль PostgreSQL в `POSTGRES_PASSWORD` и случайный секрет длиной от 32 байт в `APP_JWT_SECRET`. Для существующей локальной базы используйте её текущие реквизиты.

- **Всё в Compose.** Из корня проекта выполните `docker compose up --build`. Backend подключится к SMTP по адресу `mailpit:1025` внутри сети Compose.
- **Backend из IDE.** Из корня проекта выполните `docker compose up -d db mailpit`. Запустите `GymBookingApplication` с JDK 25 и рабочим каталогом в корне проекта. Из терминала вместо IDE можно запустить `mvn spring-boot:run`. Backend подключится к SMTP по адресу `localhost:1025`.

API доступен по адресу `http://localhost:8080/api/v1`. Вход учебного администратора — `admin@admin.com` / `adminadmin`.

### Подтверждение почты через Mailpit

Локальный SMTP работает без авторизации, SSL и STARTTLS. Отправитель по умолчанию — `no-reply@gym-booking.test`. Mailpit сохраняет письма в локальном почтовом ящике.

1. Зарегистрируйте несколько пользователей через `POST /api/v1/auth/register` с вымышленными адресами, например `student@example.test` и `trainer@example.test`, и разными никнеймами. До подтверждения почты `POST /api/v1/auth/login` вернёт `403 EMAIL_NOT_VERIFIED`.
2. Откройте [Mailpit](http://127.0.0.1:8025) и введите в поиск `to:student@example.test` или `to:trainer@example.test`. Письма для всех тестовых адресов попадают в один интерфейс.
3. Откройте письмо и перейдите по ссылке подтверждения. При `APP_PUBLIC_BASE_URL=http://localhost:8080` она ведёт на `/api/v1/auth/verify-email` локального backend и открывает страницу успешного подтверждения. После этого можно войти.

Чтобы проверить повторную отправку, вызовите `POST /api/v1/auth/resend-verification` с email ещё не подтверждённого пользователя. После предыдущей отправки должна пройти одна минута. Запрос во время cooldown вернёт `202` без нового письма. После отправки нового письма предыдущая ссылка перестанет действовать.

## Модель данных

```mermaid
erDiagram
    users ||--o| email_verifications : confirms
    users ||--o{ trainings : publishes
    users ||--o{ bookings : books
    trainings ||--o{ bookings : receives
    users ||--o{ training_feedbacks : writes
    trainings ||--o{ training_feedbacks : receives
    users ||--o{ trainer_reviews : "student writes"
    users ||--o{ trainer_reviews : "trainer receives"
    users ||--o| reward_balances : accumulates
    users ||--o{ reward_purchases : purchases
```

| Таблица | Столбцы и ограничения |
| --- | --- |
| `users` | `id BIGSERIAL PK`, `email VARCHAR(255) UNIQUE` в нижнем регистре, `password_hash VARCHAR(255)`, `first_name`, `last_name`, `nick_name VARCHAR(100) UNIQUE`, `role VARCHAR(20)`, `is_verified BOOLEAN DEFAULT FALSE`, `created_at`, `updated_at TIMESTAMPTZ`. Роли в БД — `ROLE_ADMIN`, `ROLE_TRAINER`, `ROLE_STUDENT`. Частичный уникальный индекс ограничивает число администраторов одним. |
| `email_verifications` | `id BIGSERIAL PK`, `user_id BIGINT UNIQUE FK users`, `token VARCHAR(64) UNIQUE` (SHA-256 в hex), `expires_at`, `created_at TIMESTAMPTZ`. Одна действующая ссылка на пользователя. |
| `trainings` | `id BIGSERIAL PK`, `trainer_id BIGINT FK users`, `title VARCHAR(150)`, `description TEXT NULL`, `location VARCHAR(255)`, `start_time`, `end_time TIMESTAMPTZ`, `max_capacity INT > 0`, `booked_count INT DEFAULT 0` в диапазоне от 0 до вместимости, `status VARCHAR(20) DEFAULT OPEN` со значениями `OPEN`, `CANCELLED`, `COMPLETED`, `created_at`, `updated_at TIMESTAMPTZ`. Конец позже начала. Индексы по тренеру и времени начала. |
| `bookings` | `id BIGSERIAL PK`, `training_id BIGINT FK trainings`, `student_id BIGINT FK users`, `status VARCHAR(20) DEFAULT CONFIRMED` со значениями `CONFIRMED`, `CANCELLED`, `attendance VARCHAR(20) NOT NULL DEFAULT NOT_MARKED` со значениями `NOT_MARKED`, `PRESENT`, `ABSENT`, `created_at`, `updated_at TIMESTAMPTZ`. Частичный уникальный индекс на `(training_id, student_id)` для `CONFIRMED`. Индексы по студенту и тренировке. |
| `training_feedbacks` | `id BIGSERIAL PK`, `training_id BIGINT FK trainings`, `student_id BIGINT FK users`, `rating SMALLINT` от 1 до 5, `positive_text` и `improvement_text TEXT NULL` до 2000 символов, `created_at`, `updated_at TIMESTAMPTZ`. Один фидбек на пару `(training_id, student_id)`. |
| `trainer_reviews` | `id BIGSERIAL PK`, `trainer_id` и `student_id BIGINT FK users`, `rating SMALLINT` от 1 до 5, непустой `text TEXT` до 2000 символов, `created_at`, `updated_at TIMESTAMPTZ`. Один отзыв на пару `(trainer_id, student_id)`, ID тренера и студента различаются. |
| `reward_balances` | `student_id BIGINT PK FK users`, `stars BIGINT NOT NULL DEFAULT 0 CHECK (stars >= 0)`. Отсутствующая строка означает 0 звёзд. |
| `reward_purchases` | `id BIGSERIAL PK`, `student_id BIGINT FK users`, `percent INTEGER`, `price_stars INTEGER > 0`, `request_id UUID`, `created_at TIMESTAMPTZ`. Уникальность `(student_id, request_id)`, индекс `(student_id, percent)`. Нет ссылок на тренировки и брони. |

Все внешние ключи используют `ON DELETE CASCADE`. Необязательные поля отмечены `NULL`. Для списков фидбеков и отзывов есть индексы по ресурсу с сортировкой `created_at DESC, id DESC` и отдельные индексы по студенту. Flyway создаёт администратора с BCrypt-хешем и подтверждённой почтой. [Ограничения PostgreSQL 17](https://www.postgresql.org/docs/17/ddl-constraints.html)

## API

Все маршруты доступны под `/api/v1`. В таблице указан доступ для каждого маршрута.

При публикации тренер передаёт `title` и `location` как объекты с обязательными непустыми строками `ru`, `kk`, `en`. `description` можно опустить или передать null; объект описания требует все три непустых перевода. Ответы с карточками, включая бронирования и профиль тренера, принимают `?lang=ru|kk|en` (по умолчанию `ru`) и возвращают выбранные строки с прежними именами полей. Неверный или пустой язык даёт `400 ApiError` до изменения данных. Примеры запроса и ответа — в разделе 7 [contracts.md](contracts.md).

Миграция `V6__localize_trainings.sql` добавляет версии `kk` и `en` в ту же строку `trainings`; прежние `title`, `location`, `description` содержат русский текст. Она рассчитана на пустую таблицу тренировок. У всех языков общие ID, расписание, вместимость и брони.

| Маршрут | Доступ и ответ |
| --- | --- |
| `PATCH /auth/me` | Подтверждённый STUDENT, TRAINER или ADMIN редактирует собственный профиль. `200 User`. |
| `PATCH /auth/me/password` | Подтверждённый STUDENT, TRAINER или ADMIN меняет собственный пароль. `204 No Content`. |
| `POST /auth/forgot-password` | Публичный запрос. Для корректного email всегда `202 Accepted`. |
| `PATCH /trainings/{id}/complete` | Владелец-тренер или ADMIN. Без тела. После `endTime` включительно сохраняет `COMPLETED` и возвращает `200 Training`. Повтор возвращает тренировку с прежним `updatedAt`. |
| `PATCH /trainings/{id}/attendees/{bookingId}/attendance` | Только TRAINER-владелец. `{"attendance":"PRESENT"}` или `{"attendance":"ABSENT"}`. `200 Attendee`. |
| `GET /trainings/{id}/attendees` | TRAINER-владелец или ADMIN; подтверждённые участники с `attendance`. `200 Page<Attendee>`. |
| `GET /bookings/my` | STUDENT; только собственная история, включая `attendance` каждой брони. `200 Page<Booking>`. |
| `GET /rewards/my` | STUDENT; свой баланс и все пять скидок с ценами и доступными количествами. `200 RewardsSnapshot`. |
| `POST /rewards/my/purchases` | STUDENT; обмен звёзд на одну скидку, тело `{"percent":25,"requestId":"c87e89ed-ed1e-45d4-920f-98c661f4717c"}`. `200 RewardsSnapshot`. |
| `POST /trainings/{id}/feedbacks` | STUDENT с подтверждённой бронью и `attendance=PRESENT` на завершённую тренировку. `201 TrainingFeedback`. |
| `GET`, `PATCH`, `DELETE` на `/trainings/{id}/feedbacks/my` | Автор фидбека. `200 TrainingFeedback` для чтения и обновления, `204` для удаления. |
| `GET /trainings/{id}/feedbacks?page=&size=` | Владелец-тренер или ADMIN. `200 Page<TrainingFeedback>`. |
| `POST /trainers/{trainerId}/reviews` | STUDENT. `201 TrainerReview`. |
| `GET`, `PATCH`, `DELETE` на `/trainers/{trainerId}/reviews/my` | Автор отзыва. `200 TrainerReview` для чтения и обновления, `204` для удаления. |
| `GET /trainers/{trainerId}/reviews?page=&size=` | Любая подтверждённая роль. `200 Page<TrainerReview>`. |
| `GET /trainers/{trainerId}/rating` | Любая подтверждённая роль. Например, `{"trainerId":8,"averageRating":4.25,"reviewCount":4}`. |

Фидбек принимает `{"rating":4,"positiveText":"Хороший темп","improvementText":null}`, отзыв — `{"rating":5,"text":"Понятные объяснения"}`. Ошибки используют `ApiError`. Некорректные поля дают `400 VALIDATION_FAILED`, отсутствие сессии — `401 AUTHENTICATION_REQUIRED`, а ограничения доступа — 403. Отсутствующий ресурс даёт `404 NOT_FOUND`. Дубликат или недопустимое состояние тренировки дают 409 с кодом операции.

### Профиль

Отправьте JSON, например `{"firstName":"Әлихан","nickName":"Alihan_"}`. Можно передать любое непустое подмножество `firstName`, `lastName`, `nickName`. Пропущенные поля сохраняют свои значения. Пустой объект, неизвестные поля, явный `null` и невалидные строки дают `400 VALIDATION_FAILED` с ошибками в `fields`. Неподтверждённый пользователь получает `403 EMAIL_NOT_VERIFIED`. Занятый никнейм даёт `409 NICKNAME_ALREADY_TAKEN` и откатывает весь PATCH.

При регистрации обязательны все три поля профиля. Для регистрации и PATCH строки обрабатываются `strip()` и должны содержать от 1 до 100 Unicode code points. В имени и фамилии разрешены буквы Unicode, комбинируемые знаки, обычный пробел, дефис `-`, апострофы `'` и `’`. Требуется хотя бы одна буква. Никнейм соответствует `[A-Za-z_]{1,100}`. Регистр учитывается, поэтому `Ersultan` и `ersultan` могут принадлежать разным пользователям. После успешного переименования старый никнейм освобождается. `updatedAt` меняется только при фактическом изменении профиля.

### Смена и восстановление пароля

**Из профиля.** Отправьте запрос с действующей cookie подтверждённого пользователя. Сервер определяет владельца по cookie. При успехе ответ пустой, письмо не отправляется. При слабом или совпадающем с текущим пароле сервер вернёт `400 VALIDATION_FAILED` с причиной в `fields.newPassword`. Прежний пароль продолжит работать.

```http
PATCH /api/v1/auth/me/password
Content-Type: application/json
Cookie: jwt_token=<JWT>

{"newPassword":"R8!mK2$vN"}
```

**Если пароль забыт.** Запрос доступен без входа. Для подтверждённых STUDENT и TRAINER сервер сразу сохраняет BCrypt-хеш нового случайного пароля и после коммита отправляет пароль одним письмом. Для ADMIN, неподтверждённого или неизвестного адреса пароль не меняется и письмо не отправляется. Некорректный формат email даёт `400 VALIDATION_FAILED`.

```http
POST /api/v1/auth/forgot-password
Content-Type: application/json

{"email":"student@example.test"}
```

Для любого корректного адреса ответ — `202 Accepted` с телом `{"message":"If password recovery is available for this email, we will send a message."}`. Запрос можно повторить сразу. Для входа подходит последний сохранённый пароль, даже если отправка письма завершилась ошибкой. В обоих сценариях уже выданные JWT-cookie продолжают действовать.

**Ручная проверка через Mailpit**

1. Войдите как подтверждённый студент и выполните PATCH с паролем, отличным от текущего. Проверьте `204` и вызовите `GET /api/v1/auth/me` с той же cookie — ожидается `200`.
2. Вызовите POST для этого студента без cookie. После `202` найдите письмо по запросу `to:student@example.test` и войдите через `POST /api/v1/auth/login` с паролем из письма. [Mailpit](http://127.0.0.1:8025)
3. Повторите POST. Проверьте, что вход с паролем из второго письма возвращает `200`, а с паролем из первого — `401 INVALID_CREDENTIALS`.

### Политика нового пароля

При регистрации, смене в профиле и генерации для восстановления применяется одна проверка перед BCrypt. Допустимый пример — `R8!mK2$vN`. Вход продолжает принимать существующие пароли по прежним правилам.

1. Минимум 9 Unicode code points и максимум 72 байта UTF-8.
2. Минимум по одной строчной `[a-z]` и заглавной `[A-Z]` латинской букве и цифре `[0-9]`.
3. Минимум один спецсимвол из набора `!@#$%^&*()-_=+[]{};:,.?/~`.
4. Разрешены только указанные буквы, цифры и спецсимволы. Исходная строка передаётся на хеширование без обрезки и преобразований.
5. После приведения копии к нижнему регистру проверяются три подряд повторения символа или блока длиной 2–4. Проверка охватывает всю строку, включая спецсимволы.
6. Запрещены непрерывные последовательности от 4 символов из `abcdefghijklmnopqrstuvwxyz`, `01234567890`, `qwertyuiop`, `asdfghjkl`, `zxcvbnm` и их разворотов. Сравнение идёт в нижнем регистре.
7. Для проверки слабых слов копия приводится к нижнему регистру, затем выполняются замены `@→a`, `4→a`, `0→o`, `3→e`, `1→i`, `!→i`, `$→s`, `5→s`, `7→t`. После этого удаляются символы вне `[a-z]`. Если результат содержит элемент списка после такой же обработки, сервер отклоняет пароль. Список: `password`, `passwd`, `passw0rd`, `qwerty`, `qwert`, `qwertyuiop`, `qwery`, `admin`, `administrator`, `welcome`, `letmein`, `iloveyou`, `football`, `monkey`, `dragon`, `abcabc`, `changeme`, `default`, `secret`, `test`, `guest`, `gymbooking`.

Ошибки политики возвращаются как `400 VALIDATION_FAILED` с первой причиной в `fields.password` при регистрации или `fields.newPassword` при смене из профиля.

Прошедшая тренировка остаётся `OPEN` до ручного завершения. Каталог `OPEN` показывает предстоящие тренировки, а `COMPLETED` — подтверждённые завершения. После удаления тренировки её брони и фидбеки удаляются каскадно. Среднее рассчитывается по отзывам о тренере при каждом чтении, округляется до двух знаков, а при отсутствии отзывов равно `null`.

### Ручная перекличка

Миграция `V4__add_booking_attendance.sql` добавляет к брони `attendance`: `NOT_MARKED` («Не отмечен», значение по умолчанию), `PRESENT` («Присутствовал»), `ABSENT` («Отсутствовал»). Перекличка открыта с `startTime` включительно, пока тренировка остаётся `OPEN`, даже после `endTime`. Только тренер-владелец может отмечать подтверждённые брони и менять `PRESENT` на `ABSENT` и обратно. ADMIN может читать список и завершать занятие, но не менять отметки. Посещаемость не меняет `bookedCount`.

При ручном завершении владелец или ADMIN по прежним правилам (не раньше `endTime`) одновременно переводит тренировку в `COMPLETED` и ставит `ABSENT` всем её `CONFIRMED`-броням с `NOT_MARKED`. Явные отметки и отменённые брони сохраняются. Перекличка и завершение используют одну блокировку тренировки и транзакцию; после завершения правки запрещены. Повтор завершения ничего не меняет. Старые завершённые занятия остаются с `NOT_MARKED`, новый фидбек для них без `PRESENT` недоступен; ранее оставленные фидбеки доступны автору для чтения, правок и удаления. Публичные отзывы и рейтинг по-прежнему не требуют посещения.

Ручная проверка для Ерсултана: создайте занятие с двумя подтверждёнными бронями. После начала от имени владельца вызовите `PATCH /api/v1/trainings/42/attendees/17/attendance` с `{"attendance":"PRESENT"}` — ожидается `200 Attendee` с `bookingId=17`, `attendance=PRESENT`. Вторую бронь оставьте неотмеченной. После `endTime` завершите занятие от имени ADMIN. В списке участников и личной истории должны быть соответственно `PRESENT` и `ABSENT`; POST фидбека доступен первому студенту и даёт второму `403 ATTENDANCE_REQUIRED`. Правка отметок после завершения даёт `409 ATTENDANCE_CLOSED`.

Полные примеры JSON и коды ошибок приведены в [contracts.md](contracts.md).

### Звёзды и магазин скидок

Миграция `V5__create_rewards.sql` создаёт независимые от броней баланс и покупки. Студент начинает с 0 звёзд и 0 скидок. При первом ручном завершении `OPEN → COMPLETED` каждая `CONFIRMED`-бронь с итоговым `PRESENT` приносит 1 звезду. Установка или исправление отметки звёзд не даёт. Посещения у разных тренеров суммируются. Исторические `COMPLETED` не пересчитываются; ранее созданные `OPEN` участвуют при первом завершении после внедрения. Повтор завершения не меняет награды и `updatedAt`. Удаление занятия сохраняет заработанные звёзды и покупки.

| Скидка на одно занятие | 10% | 25% | 50% | 75% | 100% |
| --- | --- | --- | --- | --- | --- |
| Цена в звёздах | 5 | 11 | 20 | 27 | 35 |

Оба маршрута `/rewards/my` доступны только подтверждённому STUDENT с действующей JWT-cookie. GET всегда возвращает все пять номиналов по возрастанию с `percent`, `priceStars`, `availableCount`. POST покупает ровно одну скидку и возвращает тот же формат с актуальным балансом. Для каждой отдельной покупки клиент создаёт UUID `requestId`; при повторе сохраняет его. Повтор успешного ключа с тем же номиналом возвращает текущий снимок без повторного списания, даже при нулевом остатке. Другой допустимый номинал с тем же ключом даёт `409 IDEMPOTENCY_CONFLICT`; недостаток звёзд — `409 INSUFFICIENT_STARS`; невалидные поля или неизвестный номинал — `400 VALIDATION_FAILED`. Одинаковые скидки можно купить с разными ключами. Количество скидок равно числу успешных покупок номинала; применение, расходование, кошелёк и платные записи пока отсутствуют.

Начисление всем участникам, итоговая перекличка и завершение входят в одну транзакцию. Покупка списывает баланс и сохраняет запись одной транзакцией; любой сбой откатывает операцию. Начисления, покупки и GET берут `PESSIMISTIC_WRITE` на существующей строке `users` до чтения или создания баланса; для группы блокировки берутся по возрастанию ID. Поэтому первая операция тоже защищена, а GET читает согласованный снимок. Под блокировкой покупка проверяет ключ до баланса. Уникальный ключ покупки и `CHECK (stars >= 0)` дополнительно закреплены в PostgreSQL.

Ручная проверка для Ерсултана: подтвердите STUDENT, накопите 11 звёзд через завершение 11 занятий с его `CONFIRMED + PRESENT`. С JWT-cookie студента вызовите `POST /api/v1/rewards/my/purchases` с `{"percent":25,"requestId":"c87e89ed-ed1e-45d4-920f-98c661f4717c"}`. Ожидается `200`, `stars=0`, у 25% — `priceStars=11`, `availableCount=1`, у остальных номиналов количество 0. Повторите то же тело: результат сохраняется. После удаления одного из занятий администратором `GET /api/v1/rewards/my` должен вернуть те же награды.

## Юнит-тесты

Запустите `mvn test` из корня проекта. Все тесты выполняются без запуска приложения, Docker и PostgreSQL.

## Логирование

Сервисы и контроллеры пишут сообщения на английском через SLF4J. Сервисы фиксируют ход операции прямо в транзакционном методе, поэтому запись о подготовленном изменении может предшествовать фиксации в БД. Письма ставятся в очередь после успешной фиксации через `@TransactionalEventListener`. Ошибка отправки записывается на уровне `ERROR` с ID пользователя, этапом SMTP, кодом ответа, если он получен, и подсказкой по причине. Для диагностики отказов и ответов 4xx задайте `LOGGING_LEVEL_COM_GYMBOOKING=DEBUG`. При ошибке 500 ищите в журнале идентификатор из ответа. Запись включает маршрут, тип первопричины и место сбоя в коде. Пароли, JWT, email, ссылки подтверждения и содержимое запросов в журналы приложения не записываются.

Бизнес-исключения наследуются от `BusinessException` через тип соответствующего HTTP-статуса. Например, `EntityNotFoundException` наследуется от `NotFoundException`. `GlobalExceptionHandler` преобразует их и ошибки валидации Spring в общий формат API.
