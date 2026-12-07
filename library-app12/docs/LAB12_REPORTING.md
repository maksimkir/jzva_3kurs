# Лабораторна №12 — Reporting

Усе в `catalog-service`. Читач оформлює замовлення книг і отримує PDF-документи; адміністратор — PDF-звіт зі списком книг
і потоковий CSV. Приклади згенерованих файлів — `docs/examples/`.

## Бібліотеки (завдання 1)

Версії перевірено на Maven Central (07.12.2026):

| Бібліотека | Версія | Примітка |
|---|---|---|
| `org.freemarker:freemarker` | **2.3.35** | Spring Boot 3.3.5 керує 2.3.33 — перевизначено властивістю `freemarker.version` у кореневому POM |
| `io.github.openhtmltopdf:openhtmltopdf-pdfbox` | **1.2.4** | підтримуваний форк; старий `com.openhtmltopdf` (1.0.10) не оновлюється з 2021; всередині PDFBox 3.0.8 |

## Ендпоінти

| Хто | Запит | Що |
|---|---|---|
| читач (JWT) | `POST /api/orders` `{"lines":[{"bookId":1,"quantity":2}]}` | оформити замовлення: ціни з book-info-service (порт `PriceLookup`, ЛР9–10), знижка, підсумки |
| читач | `GET /api/orders/{id}` | замовлення (лише своє; чуже → 404; ADMIN — будь-яке) |
| читач | `GET /api/orders/{id}/invoice.pdf` | **Рахунок на оплату** (генерується щоразу) |
| читач | `GET /api/orders/{id}/confirmation.pdf` | **Підтвердження замовлення** — генерується ОДИН раз і зберігається в БД |
| ADMIN | `GET /api/admin/reports/books.pdf` | PDF «Каталог книг»: номери сторінок, заголовок таблиці на кожній сторінці, ліміт рядків |
| ADMIN | `GET /api/admin/reports/books.csv` | весь каталог у CSV потоково (UTF-8 BOM для Excel) |

## Завдання методички

| # | Вимога | Де |
|---|---|---|
| 1 | FreeMarker + openhtmltopdf, актуальні версії | кореневий `pom.xml` (`freemarker.version`, `openhtmltopdf.version`), `catalog-service/pom.xml` |
| 2 | Шаблон документа: шапка, таблиця рядків, підсумок; стилі в окремому файлі через `#include` | `resources/reports/invoice.ftlh`, `order-confirmation.ftlh`, `order-lines.ftlh` (таблиця + підсумок); `styles.ftl` → `<style><#include "styles.ftl"></style>` |
| 3 | Шаблон отримує DTO, не entity; дати, зона, знижки, підсумки — у Java | `reporting/OrderDocument`, `BookListDocument` (DTO); `reporting/DocumentFactory` (пояс `library.reporting.zone`, формат дат і гривень); `order/OrderPricing` (суми рядків, знижка за кількістю, округлення) |
| 4 | Український текст читається: вбудований шрифт + перевірка під час старту | `resources/fonts/DejaVuSans*.ttf`; `reporting/ReportFonts`: при старті — файл є, справжній TrueType, є гліфи «Ї є ґ І Ж», інакше застосунок не стартує; шрифт вбудовується (`useFont`, subset) |
| 5 | Адмін PDF зі списком: номери сторінок, заголовок таблиці на кожній сторінці; ліміт з конфігурації → зрозуміла помилка | `reports/book-list.ftlh`; `styles.ftl`: `@page { @bottom-center { content: "Сторінка " counter(page) " з " counter(pages) } }`, `thead { display: table-header-group }`, `-fs-table-paginate: paginate`; `ReportService.bookListPdf` → `ReportTooLargeException` → 422 з порадою CSV |
| 6 | Помилка шаблону / рендерингу → помилка, а не напівпорожній документ | `TemplateRenderer` (RETHROW, HTML повністю в `StringWriter`), `PdfRenderer` (PDF повністю в `ByteArrayOutputStream`); `GlobalExceptionHandler.handleReportRendering` → 500 `application/problem+json` |
| 7 | Ще один PDF зберегти для ідемпотентності | `order/StoredDocumentService`, `OrderDocumentFile` → таблиця `order_documents` (байти + SHA-256, `UNIQUE(order_id, doc_type)`), changeset `012-orders.yaml` |
| 8 | Після перезапуску — той самий документ, а не новий | заголовки `X-Document-Source: generated / stored`, `ETag` = SHA-256; тест `ConfirmationSurvivesRestartTest` (два запуски застосунку, та сама БД) |

## Налаштування (`application.yml`)

```yaml
library:
  orders:
    currency: UAH
    discounts:
      - { min-items: 3, percent: 5 }
      - { min-items: 5, percent: 10 }
  reporting:
    zone: Europe/Kyiv
    list-max-rows: 500
    font-regular: fonts/DejaVuSans.ttf
    font-bold: fonts/DejaVuSans-Bold.ttf
  idempotency.paths: [/api/books, /api/orders]   # POST /api/orders теж приймає Idempotency-Key (ЛР10)
```

## Тести

| Що | Тест |
|---|---|
| підсумки, знижки, округлення | `catalog-service/.../order/OrderPricingTest` |
| DTO: дата в поясі Києва, гроші, знижка; рахунок PDF читається (PDFBox): шапка, рядки, підсумки, «Сторінка 1 з 1», шрифт DejaVu вбудовано; звіт на 150 книг — заголовок таблиці і «Сторінка N з M» на КОЖНІЙ сторінці; ліміт → помилка до рендерингу; помилка шаблону / XHTML → виняток; немає шрифту → старт неможливий | `.../reporting/DocumentRenderingTest` |
| замовлення (знижка, лише власник / ADMIN), 422 без ціни, PDF-ендпоінти, підтвердження `generated` → `stored` (ті самі байти й ETag), зламаний шаблон → 500 JSON (не PDF), адмін PDF і CSV | `.../order/OrderDocumentsTest` |
| перезапуск застосунку → збережений документ, той самий SHA-256 | `.../order/ConfirmationSurvivesRestartTest` |

`mvn clean verify`: common 5, book-info-contract 3, catalog-service 247, notification-service 30, book-info-service 11.

## Перевірено вживу (PostgreSQL, Keycloak, book-info-service по gRPC)

| Дія | Результат |
|---|---|
| `user`: замовлення 2 × Clean Code + 3 × Effective Java | `ORD-000001`, 5 прим., 5 248,00 → знижка 10 % 524,80 → **4 723,20 грн** |
| `invoice.pdf` | 200 `application/pdf` — `docs/examples/invoice-ORD-000001.pdf` |
| `confirmation.pdf` двічі | `X-Document-Source: generated`, потім `stored`; однаковий SHA-256 |
| **перезапуск catalog-service** → `confirmation.pdf` | `X-Document-Source: stored`, той самий ETag, файл **байт у байт** однаковий; у лозі `returned from storage` |
| `books.pdf` / `books.csv` (ADMIN); `user` | 200 / 200 (BOM + заголовок); 403 |
| `list-max-rows=1`, 2 книги | 422 «У звіті 2 записів, а PDF-звіт обмежено 1 рядками… скористайтеся CSV» |
