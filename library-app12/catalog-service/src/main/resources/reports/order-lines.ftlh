<#-- ЛР12: таблиця рядків замовлення + підсумок (спільна для рахунку й підтвердження). Числа вже обчислені в Java. -->
<table class="lines">
  <thead>
    <tr><th>№</th><th>Книга</th><th>Автор</th><th>ISBN</th><th class="num">Ціна</th><th class="num">К-сть</th><th class="num">Сума</th></tr>
  </thead>
  <tbody>
  <#list doc.lines as line>
    <tr>
      <td>${line.no}</td><td>${line.title}</td><td>${line.author}</td><td>${line.isbn}</td>
      <td class="num">${line.unitPrice}</td><td class="num">${line.quantity}</td><td class="num">${line.lineTotal}</td>
    </tr>
  </#list>
  </tbody>
</table>
<table class="totals">
  <tr><td>Разом (${doc.itemsCount} прим.)</td><td class="num">${doc.subtotal}</td></tr>
  <tr><td>${doc.discountLabel}</td><td class="num">${doc.discountAmount}</td></tr>
  <tr class="grand"><td>До сплати</td><td class="num">${doc.total}</td></tr>
</table>
