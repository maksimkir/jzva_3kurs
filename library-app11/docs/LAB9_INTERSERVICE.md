# Лабораторна №9 — Interservice communication (HTTP + gRPC)

**Сервіс A** — `catalog-service` (запитує дані). **Сервіс B** — `book-info-service` (володіє даними: рейтинг, наявність,
ціна книги за ISBN). B віддає ті самі дані двома способами — REST і gRPC. A звертається через власні інтерфейси (порти),
а спосіб (HTTP або gRPC) обирається властивістю `library.book-info.transport`.

## Три бізнес-дії

| Дія в catalog-service | Ендпоінт A (JWT) | Порт | REST у B | gRPC у B |
|---|---|---|---|---|
| Рейтинг книги | `GET /api/books/{id}/rating` | `RatingLookup` | `GET /api/book-info/{isbn}/rating` | `BookInfo/GetRating` |
| Наявність у бібліотеках-партнерах | `GET /api/books/{id}/availability` | `AvailabilityLookup` | `GET /api/book-info/{isbn}/availability` | `BookInfo/GetAvailability` |
| Ціна купівлі | `GET /api/books/{id}/price` | `PriceLookup` | `GET /api/book-info/{isbn}/price` | `BookInfo/GetPrice` |

Порти також використовує звіт з ЛР5 (`GET /api/books/{id}/report`, `ExternalBookInfoClient`).

## Схема

```
catalog-service (A)                                                         book-info-service (B)
BookInfoController ─► BookInfoQueryService ─► RatingLookup / AvailabilityLookup / PriceLookup   (порти)
                                                       │ реалізує BookInfoAdapter, обраний BookInfoAdapterConfig
                          transport: http ┌────────────┴────────────┐ transport: grpc
                       HttpBookInfoAdapter                      GrpcBookInfoAdapter
                       BookInfoHttpClient (@HttpExchange)       BookInfoGrpc stub + deadline
                       connect/read timeout                              │
                                 │ REST :8082                            │ gRPC :9092 (book-info.grpc.enabled)
                                 ▼                                       ▼
                          BookInfoController  ───►  BookInfoService  ◄───  BookInfoGrpcService
                                                     BookInfoCatalog (дані за ISBN)
```

## Модуль контрактів `book-info-contract`

* `src/main/proto/book_info.proto` — **єдиний** `.proto`: повідомлення `IsbnRequest`, `RatingReply`, `AvailabilityReply`,
  `PriceReply` і сервіс `BookInfo` з трьома `rpc`.
* Java-класи (`com.example.bookinfo.grpc.*`, `BookInfoGrpc`) генерує `protobuf-maven-plugin` під час `mvn compile`
  у `target/generated-sources/protobuf` — у репозиторії їх немає.
* `com.example.bookinfo.contract.*` — DTO REST-відповідей (`RatingResponse`, `AvailabilityResponse`, `PriceResponse`).
* Від модуля залежать обидва сервіси (`catalog-service`, `book-info-service`); один від одного вони не залежать (enforcer).

## Завдання методички

| # | Вимога | Де |
|---|---|---|
| 1 | Декларативний HTTP-клієнт у A | `catalog-service/.../bookinfo/adapter/BookInfoHttpClient.java` — Spring HTTP Interface (`@HttpExchange`, `@GetExchange`); реалізацію створює `HttpServiceProxyFactory` у `BookInfoHttpClientFactory` |
| 2 | 2–3 власні інтерфейси-порти, їх використовують контролери й сервіси | `bookinfo/RatingLookup`, `AvailabilityLookup`, `PriceLookup`; використовують `BookInfoQueryService`, `BookInfoController`, `ExternalBookInfoClient` (звіт ЛР5) |
| 3 | Один `.proto` у модулі контрактів, класи генеруються під час збірки | `book-info-contract/src/main/proto/book_info.proto`, `book-info-contract/pom.xml` (os-maven-plugin + protobuf-maven-plugin) |
| 4 | gRPC-сервер у B: стартує/зупиняється з застосунком, вимкнений за замовчуванням, порт з налаштувань, `NOT_FOUND` | `book-info-service/.../grpc/GrpcServerLifecycle.java` (`SmartLifecycle`, `@ConditionalOnProperty book-info.grpc.enabled=true`), `GrpcServerProperties`, `BookInfoGrpcService` (`Status.NOT_FOUND`); `application.yml`: `enabled: ${BOOK_INFO_GRPC_ENABLED:false}`, `port: ${BOOK_INFO_GRPC_PORT:9092}` |
| 5 | gRPC-клієнт у A — другий адаптер того самого інтерфейсу; канал з конфігурації; deadline на кожен виклик | `GrpcBookInfoAdapter` (`ManagedChannelBuilder.forTarget(target)`, `withDeadlineAfter(deadline)` у кожному виклику, канал закривається в `destroy()`) |
| 6 | Вибір адаптера властивістю; невідоме значення — застосунок не стартує | `BookInfoAdapterConfig` (`switch` по enum `Transport`); `transport: soap` → `APPLICATION FAILED TO START … Failed to bind properties under 'library.book-info.transport'` |
| 7 | REST- і gRPC-адреси — властивості з дефолтами для локального запуску, у Docker — змінні оточення | `catalog-service/.../application.yml`: `base-url: ${BOOK_INFO_HTTP_URL:http://localhost:8082}`, `target: ${BOOK_INFO_GRPC_TARGET:localhost:9092}`; `docker-compose.yml`: `http://book-info-service:8082`, `book-info-service:9092` |
| 8 | Явні тайм-аути (HTTP connect / read) і deadline (gRPC) у конфігурації | `connect-timeout: 1s`, `read-timeout: 2s`, `deadline: 2s`; у `BookInfoClientProperties` вони `@NotNull` — без них застосунок не стартує |
| 9 | Уніфіковані помилки: власні винятки → 404 / 503; решта коду не бачить `RestClientException` / `StatusRuntimeException` | `BookInfoNotFoundException`, `BookInfoUnavailableException`; перетворення — лише в адаптерах (`HttpBookInfoAdapter.call`, `GrpcBookInfoAdapter.call`); `GlobalExceptionHandler` → 404 / 503 + `Retry-After` |

### Перетворення помилок

| Ситуація | HTTP-адаптер | gRPC-адаптер | Власний виняток | Відповідь A |
|---|---|---|---|---|
| немає книги з таким ISBN | 404 | `NOT_FOUND` | `BookInfoNotFoundException` | **404** |
| у книги немає ISBN | — | — | `BookInfoNotFoundException` | **404** |
| B вимкнений (відмова з'єднання) | `ResourceAccessException` | `UNAVAILABLE` | `BookInfoUnavailableException` | **503** |
| B повільний | read timeout | `DEADLINE_EXCEEDED` | `BookInfoUnavailableException` | **503** |
| 5xx / інший статус | `HttpServerErrorException` / інші 4xx | `INTERNAL` та ін. | `BookInfoUnavailableException` | **503** |

## Тести

| Що | Тест |
|---|---|
| HTTP-адаптер: 200, 404, 5xx/400, read-timeout, відмова з'єднання (справжній локальний HTTP-сервер) | `catalog-service/.../bookinfo/adapter/HttpBookInfoAdapterTest` |
| gRPC-адаптер: відповіді, `NOT_FOUND`, інші статуси, `DEADLINE_EXCEEDED`, немає сервера, deadline у кожного виклику | `.../bookinfo/adapter/GrpcBookInfoAdapterTest` (in-process gRPC-сервер) |
| Вибір адаптера: http / grpc / невідоме значення / немає deadline | `.../bookinfo/adapter/AdapterSelectionTest` |
| 3 бізнес-дії + 404 / 503 | `.../bookinfo/BookInfoControllerTest` |
| gRPC-сервер B: стартує з застосунком, 3 rpc, `NOT_FOUND`; за замовчуванням вимкнений | `book-info-service/.../grpc/GrpcServerTest`, `BookInfoServiceApplicationTest.grpcServer_isDisabledByDefault` |
| REST B: JSON, 404 | `book-info-service/.../BookInfoControllerTest` |
| Контракт: класи згенеровано, 3 rpc | `book-info-contract/.../ContractTest` |

`mvn clean verify`: common 5, book-info-contract 3, catalog-service 198, notification-service 30, book-info-service 11.

## Запуск

```
docker compose up -d
mvn install -DskipTests
mvn -pl book-info-service spring-boot:run                                         # лише REST
mvn -pl book-info-service spring-boot:run -Dspring-boot.run.arguments=--book-info.grpc.enabled=true   # + gRPC 9092
mvn -pl catalog-service spring-boot:run                                           # transport=http
mvn -pl catalog-service spring-boot:run -Dspring-boot.run.arguments=--library.book-info.transport=grpc
```
У Docker (`docker compose --profile apps up -d --build`) book-info-service вмикає gRPC, catalog-service за замовчуванням
використовує gRPC; HTTP: `BOOK_INFO_TRANSPORT=http docker compose --profile apps up -d catalog-service`.

## Перевірено вживу (Docker)

| Дія | Результат |
|---|---|
| `GET /api/books/1/rating`, `/availability`, `/price` (grpc і http) | 200, дані з B; у лозі `transport=GRPC -> GrpcBookInfoAdapter` / `HTTP -> HttpBookInfoAdapter` |
| книга з ISBN, якого немає в B | 404 «Книгу з ISBN … не знайдено в book-info-service» |
| B зупинено | 503 за ~2 с (gRPC deadline) / ~1 с (HTTP connect-timeout), без зависання |
| `BOOK_INFO_TRANSPORT=soap` | `APPLICATION FAILED TO START`, `Failed to bind properties under 'library.book-info.transport'` |

## Що змінилось відносно ЛР8

* Новий модуль `book-info-contract` (proto + REST DTO); у кореневому POM — `grpc-bom`, версії protobuf.
* book-info-service: дані за ISBN (`BookInfoCatalog`), REST `/api/book-info/{isbn}/…`, gRPC-сервер; залежить від контракту, а не від `common`.
* catalog-service: `bookinfo/*` (порти, винятки, сервіс, контролер), `bookinfo/adapter/*`; прибрано `client/*`, `external/BookInfoApi`, `HttpBookInfoApi`; `library.services.*` → `library.book-info.*`.
