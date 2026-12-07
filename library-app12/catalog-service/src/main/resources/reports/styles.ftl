<#-- ЛР12: спільні стилі всіх PDF-документів. Підключаються в шаблонах через <#include "styles.ftl">. -->
@page {
  size: A4;
  margin: 18mm 14mm 20mm 14mm;
  @bottom-center {
    content: "Сторінка " counter(page) " з " counter(pages);
    font-family: "DejaVu Sans";
    font-size: 8pt;
    color: #666666;
  }
}
body { font-family: "DejaVu Sans"; font-size: 10pt; color: #222222; }
h1 { font-size: 16pt; margin: 0 0 4mm 0; color: #1f3a5f; }
.header { border-bottom: 2px solid #1f3a5f; padding-bottom: 3mm; margin-bottom: 5mm; }
.header td { padding: 0; vertical-align: top; }
.org { font-weight: bold; font-size: 12pt; }
.muted { color: #666666; font-size: 9pt; }
table.lines { width: 100%; border-collapse: collapse; -fs-table-paginate: paginate; }
table.lines thead { display: table-header-group; }   /* заголовок таблиці на КОЖНІЙ сторінці */
table.lines th { background: #1f3a5f; color: #ffffff; padding: 2mm; text-align: left; font-size: 9pt; }
table.lines td { border-bottom: 1px solid #d0d7e2; padding: 1.6mm 2mm; font-size: 9pt; }
table.lines tr { page-break-inside: avoid; }
.num { text-align: right; white-space: nowrap; }
table.totals { width: 45%; margin-left: 55%; margin-top: 5mm; border-collapse: collapse; }
table.totals td { padding: 1.5mm 2mm; }
table.totals tr.grand td { font-weight: bold; font-size: 12pt; border-top: 2px solid #1f3a5f; }
.note { margin-top: 8mm; font-size: 8.5pt; color: #555555; }
.stamp { margin-top: 6mm; padding: 3mm; border: 1px dashed #1f3a5f; font-size: 8.5pt; }
