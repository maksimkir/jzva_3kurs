# Лабораторна №8 — Message brokers (RabbitMQ)

catalog-service (**публікатор, producer**) і notification-service (**споживач, consumer**) взаємодіють лише через брокер
RabbitMQ. Прямих HTTP-викликів між ними немає (у ЛР7 був `POST /internal/notifications/book-created` — його прибрано).

## Три бізнес-дії

| Дія в catalog-service | Подія (DTO з `common`) | Routing key | Що робить notification-service | Де видно результат |
|---|---|---|---|---|
| Створено книгу (`POST /api/books`) | `BookCreatedEvent` | `book.created` | книга стає в чергу дайджесту (PENDING) + лист «Нова книга» | `GET http://localhost:8081/api/announcements` |
| Змінено книгу (`PUT /api/books/{id}`) | `BookUpdatedEvent` | `book.updated` | оновлює назву / автора в черзі дайджесту | те саме |
| Видалено книгу (`DELETE /api/books/{id}`, ADMIN) | `BookDeletedEvent` | `book.deleted` | книга CANCELLED — у дайджест не потрапить | те саме |

Журнал оброблених подій: `GET http://localhost:8081/api/events`. Веб-консоль RabbitMQ: http://localhost:15672 (library / library).

## Схема

```
catalog-service                                RabbitMQ                                   notification-service
BookService (@Transactional)
  publishEvent(BookCreatedEvent)  ── лише локальна подія Spring
        │ коміт успішний
        ▼
BookEventRelay (@TransactionalEventListener(AFTER_COMMIT))
  rabbitTemplate.convertAndSend ──► exchange library.book-events (topic, durable)
                                        │ binding book.*
                                        ▼
                                    queue notification.book-events (durable) ──► BookEventsListener (@RabbitListener)
                                        │ 3 невдалі спроби                          └► BookEventHandler (@Transactional,
                                        ▼                                                ідемпотентно за eventId)
                                    queue notification.book-events.dlq
```

## Файли

| Що | Де |
|---|---|
| Брокер у compose | `docker-compose.yml` — сервіс `rabbitmq` (+ volume `rabbitdata`, healthcheck) |
| Спільні DTO і імена | `common/.../events/BookEvent.java`, `BookCreatedEvent`, `BookUpdatedEvent`, `BookDeletedEvent`, `BookEventsTopology` |
| Публікація | `catalog-service/.../service/BookService.java` (publishEvent), `.../events/BookEventRelay.java` (AFTER_COMMIT → RabbitMQ), `.../events/BookEventsRabbitConfig.java` |
| Отримання | `notification-service/.../messaging/BookEventsListener.java`, `BookEventHandler.java`, `BookEventsRabbitConfig.java` |
| Ідемпотентність | таблиця `processed_events` (PK = `event_id`), changeset `notification-service/.../003-lab8-messaging.yaml` |
| Результат | `notification-service/.../api/AnnouncementController.java` |
| Налаштування брокера | `spring.rabbitmq.*` в `application.yml` обох сервісів |

## Сценарії методички

| Сценарій | Як виконано | Чим перевірено |
|---|---|---|
| **1.** Одна дія → одна подія → споживач отримує → результат видно | `BookService.create/update/delete` публікує одну подію; `BookEventHandler` змінює `pending_announcements`; `GET /api/announcements` | `BookEventsAfterCommitTest.create_publishesExactlyOneCreatedEvent_afterCommit`, `BrokerConsumerTest.publishedEvent_isConsumed_andResultIsStored` |
| **2.** Помилка / rollback → жодної події; публікація після коміту | `publishEvent` всередині транзакції — лише локальна подія; у RabbitMQ її передає `@TransactionalEventListener(phase = AFTER_COMMIT)`. Rollback — метод не викликається | `BookEventsAfterCommitTest.create_thenTransactionRollsBack_noEventPublished`, `...updateOrDeleteUnknownBook_failsAndPublishesNothing`, `...afterCommit` (у момент відправки книгу вже видно з іншого з'єднання); `BookServiceTest.failedActions_publishNoEvent` |
| **3.** Немає HTTP між сервісами; споживач не залежить від класів публікатора | Немає жодного HTTP-клієнта до notification-service і жодного HTTP-ендпоінта для catalog. Спільні лише DTO з `common`; конвертер споживача довіряє тільки пакету `com.example.library.common.events`. `maven-enforcer-plugin` забороняє залежність сервісу від сервісу | `mvn dependency:tree -pl notification-service -Dincludes=com.example` → лише `library-common` |
| **4.** Споживач зупинений → дві дії → публікатор відповідає успішно → після старту обидві оброблені | Черга `durable`, повідомлення `persistent`; черга оголошується і публікатором, тому події не губляться, навіть якщо споживач ще жодного разу не стартував. ack — лише після успішної обробки | `BrokerConsumerTest.consumerStopped_twoEventsWait_thenBothProcessedAfterRestart`, `BookEventsBrokerTest.twoActionsWithoutConsumer_bothEventsWaitInDurableQueueAsPersistentJson` (справжній RabbitMQ у Docker) |
| **5.** Та сама подія вдруге → результат той самий; unit-тест | `eventId` кожної обробленої події записується в `processed_events` у тій самій транзакції; повтор → `DUPLICATE`, нічого не змінюється | **unit:** `BookEventHandlerTest.sameCreatedEventTwice_...`, `sameDeletedEventTwice_...`; також `NotificationServiceIntegrationTest.sameEventTwice_realDatabase_...`, `BrokerConsumerTest.sameEventDeliveredTwice_processedOnce` |
| **6.** Адреса брокера зі змінної середовища; у Docker — ім'я сервісу; з IDE — за замовчуванням | `spring.rabbitmq.host: ${RABBITMQ_HOST:localhost}` (і `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`); у `docker-compose.yml` `RABBITMQ_HOST: rabbitmq` | лог у Docker: `Attempting to connect to: [rabbitmq:5672]`; з IDE — `localhost:5672` |

Додатково: зіпсоване повідомлення після 3 спроб іде в DLQ `notification.book-events.dlq`
(`BrokerConsumerTest.unreadableMessage_goesToDeadLetterQueue_andNextEventsAreStillProcessed`).

## Запуск

```
docker compose up -d                     # postgres, keycloak, rabbitmq
mvn install -DskipTests
mvn -pl book-info-service spring-boot:run
mvn -pl notification-service spring-boot:run
mvn -pl catalog-service spring-boot:run
```
або все в контейнерах: `mvn package -DskipTests`, потім `docker compose --profile apps up -d --build`.

### Перевірка сценарію 4 вручну
1. Зупинити notification-service (Ctrl+C у його терміналі або `docker compose stop notification-service`).
2. Двічі створити книгу (UI або Postman) — обидва рази 201.
3. http://localhost:15672 → Queues → `notification.book-events`: **Ready = 2**.
4. Запустити notification-service знову → черга 0, у `GET http://localhost:8081/api/announcements` обидві книги.

## Тести

`mvn clean verify` з кореня: common 5, catalog-service 183, notification-service 30, book-info-service 10.
Тести зі справжнім RabbitMQ (`BookEventsBrokerTest`, `BrokerConsumerTest`) використовують Testcontainers:
якщо Docker не запущено, вони пропускаються (skipped), решта тестів працює без брокера.

## Що змінилось відносно ЛР7

* catalog-service: прибрано `notification/*` (HTTP-клієнт, @Async-виклик), `notificationRestClient`, `X-Internal-Api-Key`; додано `events/*`, `spring-boot-starter-amqp`.
* notification-service: прибрано `NotificationController`, `BookCreatedService`, `InternalApiKeyFilter`; додано `messaging/*`, `api/AnnouncementController`, `processed_events`, `cancelled_at`.
* common: `BookCreatedNotification` замінено подіями `events/*`.
* ЛР5: тести «лист у фоні» прибрано — лист більше не @Async-виклик з catalog, а реакція notification-service на подію.
