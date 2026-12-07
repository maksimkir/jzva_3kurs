<?xml version="1.0" encoding="UTF-8"?>
<#-- ЛР12: адміністративний звіт зі списком книг. Номери сторінок — у styles.ftl (@page), заголовок таблиці
     повторюється на кожній сторінці (thead + -fs-table-paginate). -->
<html xmlns="http://www.w3.org/1999/xhtml" lang="uk">
<head>
  <meta charset="UTF-8"/>
  <title>${doc.title}</title>
  <style><#include "styles.ftl"></style>
</head>
<body>
  <div class="header">
    <h1>${doc.title}</h1>
    <div class="muted">Сформовано ${doc.generatedAt} · користувач: ${doc.generatedBy} · записів: ${doc.totalRows}</div>
  </div>

  <table class="lines">
    <thead>
      <tr><th>№</th><th>ID</th><th>Назва</th><th>Автор</th><th>ISBN</th><th>Рік</th><th>Створив</th><th>Змінено</th></tr>
    </thead>
    <tbody>
    <#list doc.rows as row>
      <tr>
        <td>${row.no}</td><td>${row.id}</td><td>${row.title}</td><td>${row.author}</td><td>${row.isbn}</td>
        <td>${row.publishedYear}</td><td>${row.createdBy}</td><td>${row.updatedAt}</td>
      </tr>
    </#list>
    </tbody>
  </table>
</body>
</html>
