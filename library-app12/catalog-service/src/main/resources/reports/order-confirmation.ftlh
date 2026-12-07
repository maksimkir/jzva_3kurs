<?xml version="1.0" encoding="UTF-8"?>
<#-- ЛР12: ПІДТВЕРДЖЕННЯ замовлення. Генерується ОДИН раз і зберігається в БД (order_documents). -->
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
        <div>Замовлення № <b>${doc.number}</b></div>
        <div class="muted">оформлено ${doc.issuedAt} (${doc.zone})</div>
      </td>
    </tr>
  </table>

  <p>Шановний(а) <b>${doc.customer}</b>, ваше замовлення прийнято. Склад замовлення:</p>

  <#include "order-lines.ftlh">

  <div class="stamp">
    Документ сформовано ${doc.generatedAt} і збережено. Повторні запити (зокрема після перезапуску сервісу)
    отримують саме цей примірник — новий не генерується.
  </div>
</body>
</html>
