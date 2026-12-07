package com.example.library.order;

import com.example.library.audit.CurrentAuditor;
import com.example.library.bookinfo.BookInfoNotFoundException;
import com.example.library.bookinfo.BookPrice;
import com.example.library.bookinfo.PriceLookup;
import com.example.library.dto.BookDto;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.service.BookService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ЛР12 — оформлення замовлення: ціни з book-info-service (порт PriceLookup з ЛР9 / ЛР10), підсумки — OrderPricing.
 * Читач бачить лише СВОЇ замовлення; ADMIN — будь-які. Чуже замовлення -> 404 (не розкриваємо, що воно існує).
 */
@Service
@RequiredArgsConstructor
public class OrderService {

    private final BookOrderRepository orders;
    private final BookService books;
    private final PriceLookup prices;
    private final OrderProperties properties;

    @Transactional
    public BookOrder create(CreateOrderRequest request) {
        BookOrder order = new BookOrder();
        order.setCustomer(CurrentAuditor.resolve());
        order.setCurrency(properties.currency());
        for (CreateOrderRequest.Line requested : request.lines()) {
            BookDto book = books.findById(requested.bookId());          // немає книги -> 404
            BookPrice price = priceOf(book);
            BookOrderLine line = new BookOrderLine();
            line.setBookId(book.getId());
            line.setTitle(book.getTitle());
            line.setAuthor(book.getAuthor());
            line.setIsbn(book.getIsbn());
            line.setUnitPrice(price.amount());
            line.setQuantity(requested.quantity());
            line.setLineTotal(OrderPricing.lineTotal(price.amount(), requested.quantity()));
            order.addLine(line);
        }
        OrderPricing.Totals totals = OrderPricing.totals(order.getLines(), properties.discounts());
        order.setItemsCount(totals.itemsCount());
        order.setSubtotal(totals.subtotal());
        order.setDiscountPercent(totals.discountPercent());
        order.setDiscountAmount(totals.discountAmount());
        order.setTotal(totals.total());
        return orders.save(order);
    }

    @Transactional(readOnly = true)
    public BookOrder get(Long id) {
        BookOrder order = orders.findById(id).orElseThrow(() -> notFound(id));
        if (!order.getCustomer().equals(CurrentAuditor.resolve()) && !isAdmin()) {
            throw notFound(id);
        }
        return order;
    }

    private BookPrice priceOf(BookDto book) {
        if (book.getIsbn() == null || book.getIsbn().isBlank()) {
            throw new OrderValidationException("Книгу «" + book.getTitle() + "» не можна замовити: немає ISBN, тож невідома ціна");
        }
        try {
            return prices.findPrice(book.getIsbn());                     // недоступно / вимикач -> 503 (ЛР9 / ЛР10)
        } catch (BookInfoNotFoundException e) {
            throw new OrderValidationException("Для книги «" + book.getTitle() + "» немає ціни в book-info-service");
        }
    }

    private static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    private static ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Order with id " + id + " not found");
    }
}
