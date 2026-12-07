<?xml version="1.0" encoding="UTF-8"?>
<#-- ЛР12: РАХУНОК за замовленням. Отримує OrderDocument (DTO), а не entity. -->
<html xmlns="http://www.w3.org/1999/xhtml" lang="uk">
<head>
  <meta charset="UTF-8"/>
  <title>${doc.title} ${doc.number}</title>
  <style><#include "styles.ftl"></style>
</head>
<body>
  <table class="header" style="width:100%">
    <tr>
      <td>
        <div class="org">Бібліотека «Library app»</div>
        <div class="muted">м. Київ, вул. Книжкова, 1 · library@example.com</div>
      </td>
      <td style="text-align:right">
        <h1>${doc.title}</h1>
        <div>№ <b>${doc.number}</b></div>
        <div class="muted">від ${doc.issuedAt} (${doc.zone})</div>
      </td>
    </tr>
  </table>

  <p>Платник: <b>${doc.customer}</b></p>

  <#include "order-lines.ftlh">

  <p class="note">${doc.totalInWordsHint}. Рахунок дійсний 3 банківські дні. Сформовано ${doc.generatedAt}.</p>
</body>
</html>
