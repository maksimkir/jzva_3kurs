# Лабораторна №11 — Auditing

Усе в `catalog-service`. Хто і коли створив / змінив дані (Spring Data auditing), повна історія змін книг (Hibernate Envers),
безпечний пакетний імпорт книг з CSV (Spring Batch) і версіонування рядків тригерами PostgreSQL.

## Завдання методички

| # | Вимога | Де |
|---|---|---|
| 1 | audit fields у трьох сутностях через Spring Data auditing + AuditorAware | `audit/AuditableEntity` (`@CreatedDate`, `@CreatedBy`, `@LastModifiedDate`, `@LastModifiedBy`, `AuditingEntityListener`); сутності `Book`, `CatalogReport`, `IdempotencyRecord`; `audit/AuditingConfig` (`@EnableJpaAuditing`), `audit/SecurityAuditorAware`; міграція `008-audit-columns.yaml` |
| 2 | Користувач — із SecurityContext | `audit/CurrentAuditor.resolve()` → `SecurityContextHolder…getAuthentication().getName()` (preferred_username з JWT / OIDC) |
| 3 | Користувача немає | `CurrentAuditor.SYSTEM = "system"`: Quartz-звіт (`CatalogReport`), `@Scheduled`, анонім. Рядки, що існували до міграції, — `migration`. Тести `AuditingTest.noUserInSecurityContext_auditorIsSystem`, `catalogReportFromScheduledJob_isCreatedBySystem` |
| 4 | Історія через Envers: кожна версія, автор і час | `Book` — `@Audited`; власна ревізія `entity/AuditRevision` (номер, час, **username**) + `audit/AuditRevisionListener`; таблиці `audit_revisions`, `books_aud` (`009-envers.yaml`); `store_data_at_delete: true` |
| 4.1 | `@NotAudited` для неважливого поля | `Book.rowVersion` — технічний лічильник, який веде тригер БД; номер і порядок версій Envers і так зберігає в ревізії (`rev`), дублювати його в історії — зайві дані. Audit fields у `books_aud` теж немає: автор і час уже є в ревізії |
| 5 | Endpoint історії для ADMIN | `GET /api/admin/books/{id}/history` — `audit/BookHistoryController`, `BookHistoryService` (AuditReader); `/api/admin/**` → лише ADMIN (SecurityConfig) |
| 6 | Chunk-oriented job: reader, processor, writer, chunk size з конфігурації | `importing/BookImportJobConfig`: `FlatFileItemReader` → `BookImportProcessor` → `BookImportWriter`, `.chunk(library.import.chunk-size)` |
| 7 | Processor: правила, нові створює, наявні оновлює, незмінені → `null` | `BookImportProcessor`: число в році + Bean Validation `BookDto` (у т.ч. `@ValidIsbnAndYear` з ЛР3); пошук за ISBN або назвою+автором; `null` для незмінених (filterCount) |
| 8 | Skip з лімітом, кожен skip у лозі з номером рядка й причиною | `.faultTolerant().skip(InvalidCsvRowException).skip(FlatFileParseException).skipLimit(library.import.skip-limit)`; `BookImportSkipListener`: `[import] skip line 6: publishedYear: 'abc' не є числом` |
| 9 | Імпорт з власним identity | `ImportIdentityListener`: на час кроку в SecurityContext — `system:csv-import`; в audit і в ревізіях Envers — саме він. Хто запустив — параметр job-а `launchedBy` |
| 10 | REST: 202 + id; статус з read / write / filter / skip | `POST /api/admin/imports/books?file=…` → 202 + `Location`; `GET /api/admin/imports/{executionId}` — `importing/BookImportController`, `BookImportService` |
| 11 | Повторний імпорт того самого файлу → 409; параметр для свідомого повтору | ідентифікуючі параметри `file` + `checksum` (SHA-256 вмісту) → `JobInstanceAlreadyCompleteException` → 409; `force=true` додає `rerunAt` → новий JobInstance |
| 12 | Захист імені файлу від path traversal | `importing/ImportFiles.resolve`: лише ім'я `[A-Za-z0-9][A-Za-z0-9._-]*.csv`, `normalize()` + `startsWith(каталог)`, `toRealPath()` теж у каталозі; інакше 400 |
| 13 | Таблиці Spring Batch і аудиту — міграціями | `008-audit-columns.yaml`, `009-envers.yaml`, `010-spring-batch.yaml` (офіційні `schema-postgresql.sql` / `schema-h2.sql` зі spring-batch-core), `011-book-row-version.yaml`; `spring.batch.jdbc.initialize-schema: never`, `ddl-auto: validate` |
| 14* | Версіонування засобами БД (функції + тригери) | `011-book-row-version.yaml` (PostgreSQL): `books_bump_row_version()` + `BEFORE UPDATE` → `books.row_version + 1`; `books_keep_old_version()` + `AFTER UPDATE OR DELETE` → знімок попередньої версії в `books_db_versions`. У застосунку — `@Generated` (лише читання) |

## Налаштування (`catalog-service/src/main/resources/application.yml`)

```yaml
spring.jpa.properties.org.hibernate.envers.store_data_at_delete: true
spring.batch.jdbc.initialize-schema: never
spring.batch.job.enabled: false
library.import.directory: ${IMPORT_DIR:../imports}   # ЛР12: тип String — відносний шлях з .. теж працює
library.import.chunk-size: 50
library.import.skip-limit: 10
```
У Docker: `IMPORT_DIR=/imports`, каталог `./imports` змонтовано лише для читання; приклад — `imports/books-sample.csv`.

## Тести

| Що | Тест |
|---|---|
| audit fields з SecurityContext, update іншим користувачем, без користувача / анонім → system, Quartz-звіт → system, seed → migration | `catalog-service/.../audit/AuditingTest` |
| Envers: ADD / MOD / DEL з авторами, `row_version` немає в `books_aud`, endpoint + 404 | `.../audit/BookHistoryTest` |
| імпорт: лічильники, skip з номерами рядків, audit = `system:csv-import`, 409, `force`, ліміт skip → FAILED, path traversal, REST 202 / статус / 409 / 400 / 404 | `.../importing/BookImportJobTest` |
| тригери PostgreSQL: версія 1 → 2 → 3, прямий SQL → 4, знімки старих версій (справжній PostgreSQL, Testcontainers) | `.../audit/PostgresRowVersionTriggerTest` |

`mvn clean verify`: common 5, book-info-contract 3, catalog-service 228, notification-service 30, book-info-service 11.

## Перевірено вживу (Docker, PostgreSQL)

| Дія | Результат |
|---|---|
| `user` створює книгу, `admin` змінює | `createdBy: user`, `updatedBy: admin`, `rowVersion: 2` |
| `GET /api/admin/books/3/history` | ADD (user) → MOD (admin) з часом; для `user` — 403 |
| `POST /api/admin/imports/books?file=books-sample.csv` | 202 + `Location: /api/admin/imports/1`; статус: read 8, write 4, filter 1, skip 4 (read 1 + process 3) |
| лог | `skip line 5: title: must not be blank`, `line 6: publishedYear: 'abc' не є числом`, `line 7: cannot parse CSV …`, `line 9: isbn: …` |
| повтор / `force=true` | 409 / 202, write 0, filter 5 |
| `file=../../etc/passwd`, `file=..%2Fdocker-compose.yml`, `missing.csv` | 400, 400, 404 |
| БД | нові книги `created_by = system:csv-import`, оновлена — `updated_by = system:csv-import`, `row_version = 2`; ревізія Envers з `username = system:csv-import` |
