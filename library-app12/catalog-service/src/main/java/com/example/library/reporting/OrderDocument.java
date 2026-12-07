package com.example.library.reporting;

import java.util.List;

/**
 * ЛР12 — дані для ДРУКУ рахунку / підтвердження замовлення. Шаблон отримує цей DTO, а не entity:
 * усі дати (у потрібному поясі), знижка й підсумки вже обчислені й відформатовані в Java.
 */
public record OrderDocument(String title, String number, String issuedAt, String zone, String customer,
                            List<Line> lines, int itemsCount, String subtotal, String discountLabel,
                            String discountAmount, String total, String totalInWordsHint, String generatedAt) {

    public record Line(int no, String title, String author, String isbn, String unitPrice, int quantity, String lineTotal) {
    }
}
