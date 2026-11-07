# API-контракты Gym Booking System

## Общие правила HTTP

Все пути ниже начинаются с `/api/v1`. Запросы с телом принимают `application/json`. Проверка CSRF отключена. При вызове из разрешённого фронтенда на другом порту используйте `credentials: "include"`. GET подтверждения почты открывается обычной ссылкой.

Пагинируемые ответы имеют форму `{"items":[...],"page":0,"size":20,"total":42}`. Параметры `page` (от 0) и `size` (1–100) по умолчанию равны 0 и 20. ID в путях — положительные целые. Даты принимаются с часовым смещением в ISO 8601, например `2027-03-01T18:00:00+05:00`. Даты в ответах возвращаются в UTC. Поддерживаются годы с 0001 по 9999 в UTC и точность до микросекунд.

Ошибки возвращают `{"code":"VALIDATION_FAILED","message":"Correct the listed request fields and try again.","fields":{"role":"must be one of TRAINER, STUDENT"}}`. Для логики клиента используйте стабильный `code`. Поле `message` объясняет причину на английском, а `fields` содержит ошибки отдельных полей. При отсутствии ошибок отдельных полей `fields` возвращается как пустой объект. Защищённые пути проходят проверку доступа до маршрутизации и валидации. Общие ответы приведены в таблице.

| HTTP | Коды |
| --- | --- |
| 400 | `VALIDATION_FAILED` (поля, параметры, JSON, диапазон дат) |
| 401 | `AUTHENTICATION_REQUIRED` (cookie отсутствует, просрочена или недействительна), `INVALID_CREDENTIALS` (логин) |
| 403 | `ACCESS_DENIED` (роль или владелец), `EMAIL_NOT_VERIFIED`, `ORIGIN_NOT_ALLOWED` (источник браузера) |
| 404 | `NOT_FOUND` (ресурс или маршрут) |
| 405 / 406 / 415 | `METHOD_NOT_ALLOWED` / `NOT_ACCEPTABLE` / `UNSUPPORTED_MEDIA_TYPE` |
| 409 | Конфликт состояния. Коды указаны у маршрутов. |
| 500 | `INTERNAL_ERROR`. Сообщение содержит идентификатор для поиска ошибки в журнале. |

## Представления

- `User` — `{id,email,firstName,lastName,nickName,role,verified,createdAt,updatedAt}`. Роль в JSON — `ADMIN`, `TRAINER` или `STUDENT`.
- `Training` — `{id,trainerId,title,description,location,startTime,endTime,maxCapacity,bookedCount,status,createdAt,updatedAt}`. `description` может быть `null`.
- `Booking` — `{id,studentId,trainingId,status,createdAt,updatedAt,training}`, где `training` — объект `Training`.
- `Attendee` — `{bookingId,studentId,firstName,lastName,nickName,bookedAt}`.
- `Message` — `{message}`.

## Аутентификация

| Метод и путь | Доступ | Запрос | Успех и крайние случаи |
| --- | --- | --- | --- |
| `POST /auth/register` | Public | `{email,password,firstName,lastName,nickName,role}` | 201, `User` и cookie. Роль только `TRAINER` или `STUDENT`, имена от 1 до 100 символов после удаления пробелов по краям, email до 255 символов, пароль от 8 символов и до 72 байт UTF-8. Email приводится к нижнему регистру. Никнейм уникален среди всех пользователей и сравнивается с учётом регистра после удаления пробелов по краям. Повтор email — 409 `EMAIL_ALREADY_REGISTERED`. Занятый никнейм — 409 `NICKNAME_ALREADY_TAKEN` с сообщением `This nickname is already taken. Choose a different nickname.` Пользователь и запись верификации создаются атомарно. Письмо отправляется асинхронно после фиксации. |
| `GET /auth/verify-email` | Public | `?token=<строка из письма>` | 200, HTML-страница при `Accept: text/html` или JSON `Message` для API. Оба ответа сообщают, что профиль подтверждён и можно вернуться в Gym Booking. Токен действует 24 часа и используется один раз. Проверка отмечает почту подтверждённой и удаляет токен в одной транзакции. Отсутствующий, просроченный, заменённый или использованный токен — 400 `INVALID_VERIFICATION_TOKEN`. |
| `POST /auth/resend-verification` | Public | `{email}` | 202, одинаковый `Message` для любого валидного email. Для неподтверждённого адреса генерирует новую ссылку после 60 секунд с предыдущего запроса на отправку. Предыдущая ссылка перестаёт действовать. |
| `POST /auth/login` | Public | `{email,password}` | 200, `User` и cookie. Неверный email или пароль — 401. Правильный пароль при неподтверждённой почте — 403. |
| `POST /auth/logout` | Authenticated | Без тела | 204. Удаляет cookie с теми же атрибутами, `Max-Age=0` и прошедшим `Expires`. Работает и для неподтверждённого пользователя с действующей cookie регистрации. |
| `GET /auth/me` | Authenticated | — | 200, `User`. Неподтверждённый пользователь с действующей cookie регистрации видит `verified:false`. |

### Примеры тела запроса

**`POST /auth/register`**

```json
{
  "email": "test@example.test",
  "password": "test-password",
  "firstName": "Test",
  "lastName": "Test",
  "nickName": "test-trainer",
  "role": "TRAINER"
}
```

**`POST /auth/resend-verification`**

```json
{
  "email": "test@example.test"
}
```

**`POST /auth/login`**

```json
{
  "email": "test@example.test",
  "password": "test-password"
}
```

`HEAD /auth/verify-email` возвращает 405 с заголовком `Allow: GET` и не использует токен. Регистрация и вход выдают `jwt_token` с `Path=/; HttpOnly; SameSite=Lax; Max-Age=86400` и настраиваемым `Secure`. Подписанный HS256 JWT живёт 24 часа. На каждом запросе роль и статус почты читаются из БД. Cookie регистрации до верификации даёт доступ к `me` и `logout`, после верификации — к операциям соответствующей роли. Логаут удаляет cookie на клиенте. Токены подтверждения генерируются из 32 случайных байт и хранятся в виде SHA-256. Очередь писем хранится в памяти приложения. При сбое доставки или перезапуске пользователь может запросить новое письмо.

## Тренировки

| Метод и путь | Доступ | Запрос | Успех и крайние случаи |
| --- | --- | --- | --- |
| `POST /trainings` | Trainer | `{title,description?,location,startTime,endTime,maxCapacity}` | 201, `Training` и `Location`. Заголовок и место обязательны, до 150 и 255 символов. Описание до 10000 символов. Вместимость положительна. Начало строго в будущем, конец позже начала. Статус `OPEN`, счётчик 0. |
| `GET /trainings` | Authenticated | `?status=OPEN&from=...&page=0&size=20` | 200, страница `Training`. По умолчанию `OPEN`. Для `OPEN` показываются будущие тренировки, включая заполненные. `from` — нижняя включительная граница начала. Явные `CANCELLED` и `COMPLETED` показывают соответствующую историю. Сортировка по началу и ID по возрастанию. |
| `GET /trainings/{id}` | Authenticated | — | 200, `Training` любого статуса. 404 при отсутствии. |
| `PATCH /trainings/{id}/cancel` | Trainer-владелец, Admin | Без тела | 200, `Training`. Статус меняется на `CANCELLED`, подтверждённые брони отменяются, счётчик обнуляется в одной транзакции. Повтор возвращает тот же результат. После начала — 409 `TRAINING_NOT_CANCELLABLE`. |
| `GET /trainings/my-published` | Trainer | `page,size` | 200, страница собственных `Training` всех статусов, от более позднего начала к раннему, затем по ID по убыванию. |
| `GET /trainings/{id}/attendees` | Trainer-владелец, Admin | `page,size` | 200, страница `Attendee` по подтверждённым броням в порядке создания, затем по ID. У отменённой тренировки список пуст. |

### Пример тела запроса для `POST /trainings`

```json
{
  "title": "Test Training",
  "description": "Test description",
  "location": "Test Gym",
  "startTime": "2027-03-01T18:00:00+05:00",
  "endTime": "2027-03-01T19:00:00+05:00",
  "maxCapacity": 10
}
```

Поля `startTime` и `endTime` передаются строками ISO 8601 со смещением. Этот же интервал в UTC записывается как `2027-03-01T13:00:00Z` и `2027-03-01T14:00:00Z`. Начало должно быть в будущем, а конец — позже начала.

Бизнес-маршруты доступны после верификации. Для тренировки со статусом `OPEN` после `endTime` API вычисляет `COMPLETED` при чтении. Между началом и концом тренировка остаётся `OPEN` в деталях, каталог будущих занятий её уже скрывает.

## Бронирование

| Метод и путь | Доступ | Запрос | Успех и крайние случаи |
| --- | --- | --- | --- |
| `POST /trainings/{id}/bookings` | Student | Без тела | 201, `Booking`. При повторной активной записи — 409 `ALREADY_BOOKED`, при заполнении — 409 `TRAINING_FULL`, при отмене, завершении или наступившем начале — 409 `TRAINING_NOT_BOOKABLE`. |
| `DELETE /bookings/{bookingId}` | Student-владелец | Без тела | 204. Переводит запись в `CANCELLED`, освобождает место. Повтор для собственной отменённой записи возвращает 204. После начала активную запись отменить нельзя (409 `BOOKING_NOT_CANCELLABLE`). |
| `GET /bookings/my` | Student | `page,size` | 200, страница всех собственных `Booking`, включая отменённые и прошедшие, по дате создания и ID от новых к старым. |

Операции, меняющие запись или счётчик, сначала блокируют строку тренировки. Бронь и счётчик обновляются в одной транзакции. Повторная запись после отмены создаёт новую строку, сохраняя историю. Для отмены записи сначала определяется ID тренировки, затем после получения блокировки заново читается состояние записи.

## Администрирование

| Метод и путь | Доступ | Запрос | Успех и крайние случаи |
| --- | --- | --- | --- |
| `GET /admin/users` | Admin | `page,size` | 200, страница `User` по ID, включая неподтверждённые учётные записи. |
| `DELETE /admin/trainings/{id}` | Admin | Без тела | 204. Удаляет тренировку и её брони каскадно. Для отсутствующего ID — 404. |
