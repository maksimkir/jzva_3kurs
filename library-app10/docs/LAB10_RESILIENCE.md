# Лабораторна №10 — Resilience

Три бізнес-дії з ЛР9 (рейтинг / наявність / ціна книги з book-info-service) огорнуто шаблонами стійкості;
`POST /api/books` приймає `Idempotency-Key`; заплановане завдання захищене ShedLock і виконується на одному інстансі.

## 1. Resilience4j

```
BookInfoController / BookInfoQueryService / ExternalBookInfoClient      (знають лише порти — без змін)
        │  RatingLookup / AvailabilityLookup / PriceLookup
        ▼
ResilientBookInfoAdapter  (@Primary, декоратор)   @Retry(bookInfo) -> @CircuitBreaker(bookInfo, fallback)
        │  огортає бін "bookInfoTransportAdapter"
        ▼
HttpBookInfoAdapter | GrpcBookInfoAdapter   (з ЛР9, за library.book-info.transport)
```

| Вимога | Де |
|---|---|
| a. Декоратор порту з анотаціями Resilience4j; контролери й сервіси не знають про Resilience4j | `catalog-service/.../bookinfo/resilience/ResilientBookInfoAdapter.java` — `implements BookInfoAdapter` (усі три порти), огортає `@Qualifier("bookInfoTransportAdapter")`, `@Primary`; у `BookInfoQueryService`, `BookInfoController` жодних змін |
| b. Retry лише для тимчасових помилок | `resilience4j.retry.instances.bookInfo.retry-exceptions: BookInfoUnavailableException` (з'єднання, тайм-аут, deadline, 5xx); `ignore-exceptions`: `BookInfoNotFoundException`, `BookInfoCircuitOpenException` |
| c. Circuit Breaker: розмикається після збоїв, відхиляє без виклику B, після паузи пробні запити → CLOSED; «не знайдено» — не збій | `resilience4j.circuitbreaker.instances.bookInfo`: вікно 10, мінімум 5, поріг 50 %, `wait-duration-in-open-state: 15s`, 2 пробні запити, `record-exceptions: BookInfoUnavailableException`, `ignore-exceptions: BookInfoNotFoundException` |
| d. Fallback: «відхилено» → власний виняток → 503 з поясненням, окремо від звичайних помилок | fallback-методи для `CallNotPermittedException` → `BookInfoCircuitOpenException`; `GlobalExceptionHandler.handleCircuitOpen` → 503, `title: Circuit breaker open`, `Retry-After` = час розімкнення |
| e. Усі числа в YAML | `catalog-service/src/main/resources/application.yml`, розділ `resilience4j` |
| f. Логи: кожна повторна спроба і кожна зміна стану | `bookinfo/resilience/ResilienceEventLogging.java`: `[resilience] retry 'bookInfo': attempt #N failed …`, `… gave up after N attempt(s)`, `[resilience] circuit breaker 'bookInfo': CLOSED -> OPEN` |

Порядок аспектів Resilience4j: `Retry( CircuitBreaker( виклик ) )` — кожна спроба рахується вимикачем;
коли він розімкнений, fallback кидає `BookInfoCircuitOpenException`, а Retry її не повторює.

## 2. Idempotency-Key — `POST /api/books`

| Вимога | Де |
|---|---|
| a. POST, що створює об'єкт, приймає `Idempotency-Key` | `idempotency/IdempotencyFilter.java` (шляхи — `library.idempotency.paths`); контролер не змінювався |
| b. Перший запит обробляється, відповідь зберігається; повтор — та сама відповідь без повторного створення | `IdempotencyService.reserve / complete`, таблиця `idempotency_keys` (changeset 006); повтор: той самий статус і тіло + `Idempotent-Replayed: true` |
| c. Ключ прив'язаний до користувача; 5xx не зберігаються; без заголовка — як завжди | `UNIQUE(username, idem_key)`, користувач — з Spring Security; `status >= 500` або виняток → `release` (запис видаляється); `shouldNotFilter` без заголовка |

Додатково: той самий ключ з іншим тілом → **422**; поки перший запит із цим ключем ще обробляється → **409**;
ключі старші за `library.idempotency.ttl` (24h) видаляє заплановане завдання з частини 3.

## 3. ShedLock

| Вимога | Де |
|---|---|
| a. `@Scheduled`-метод | `scheduling/lock/IdempotencyKeyCleanupJob.purgeExpiredKeys` — `cron: "0 * * * * *"` (щохвилини) |
| b. ShedLock, блокування в БД | `@SchedulerLock(name = "idempotencyKeyCleanup", lockAtLeastFor = 30s, lockAtMostFor = 5m)`; `SchedulerLockConfig` — `@EnableSchedulerLock`, `JdbcTemplateLockProvider.usingDbTime()`; таблиця `shedlock` (changeset 007) |
| c. Два інстанси — метод працює лише на одному | `docker compose --profile apps --profile two-instances up -d --build` (catalog-1 :8080, catalog-2 :8083); журнал `scheduled_job_runs`, `GET /api/admin/scheduled-runs` (ADMIN) |

## Тести

| Що | Тест |
|---|---|
| декоратор — проксі Resilience4j; retry з логами; «не знайдено» без повторів і не відкриває вимикач; OPEN → відхилення без виклику B; HALF_OPEN → CLOSED; невдалий пробний → OPEN | `catalog-service/.../bookinfo/resilience/ResilientBookInfoAdapterTest` |
| 503 «Circuit breaker open» + Retry-After | `.../bookinfo/BookInfoControllerTest.circuitOpen_returns503WithOwnExplanationAndRetryAfter` |
| той самий ключ → та сама відповідь, 1 книга; два користувачі; без заголовка; 5xx не зберігається; 422; 409; очищення за TTL | `.../idempotency/IdempotencyFilterTest` |
| два інстанси (два Spring-контексти, спільна БД) одночасно → 1 запуск; другий одразу після першого — пропущено | `.../scheduling/lock/ShedLockTwoInstancesTest` |

`mvn clean verify`: common 5, book-info-contract 3, catalog-service 214, notification-service 30, book-info-service 11.

## Перевірено вживу (Docker, два інстанси catalog-service)

| Дія | Результат |
|---|---|
| `POST /api/books` двічі з `Idempotency-Key: key-42` (admin) | обидва 201, той самий `id`, другий з `Idempotent-Replayed: true` |
| той самий ключ на ДРУГОМУ інстансі (:8083) | та сама збережена відповідь (ключі — у спільній БД) |
| той самий ключ від `user` | нова книга (ключ прив'язаний до користувача) |
| той самий ключ з іншим тілом | 422 |
| book-info-service зупинено, `GET /api/books/1/rating` | 1-й виклик: 3 спроби в логах, 503 «недоступний»; далі `CLOSED -> OPEN`, 503 «Circuit breaker open» за ~10 мс без звернення до B |
| B запущено, через 15 с | `OPEN -> HALF_OPEN`, пробні запити 200, `HALF_OPEN -> CLOSED` |
| `GET /api/admin/scheduled-runs` | щохвилини рівно один запис: 20:10 catalog-2, 20:11 catalog-2, 20:12 catalog-2, 20:13 catalog-1 |
