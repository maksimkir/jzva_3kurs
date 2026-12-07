package com.example.library.bookinfo;

import com.example.library.dto.BookDto;
import com.example.library.exception.GlobalExceptionHandler;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.service.BookService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ЛР9 — три бізнес-дії через HTTP-ендпоінти catalog-service і уніфікована обробка помилок:
 * BookInfoNotFoundException -> 404, BookInfoUnavailableException -> 503 (незалежно від адаптера).
 */
class BookInfoControllerTest {

    /** Порти, поведінку яких задає тест (замість HTTP / gRPC адаптера). */
    static class FakePorts implements RatingLookup, AvailabilityLookup, PriceLookup {
        RuntimeException failure;

        private void maybeFail() {
            if (failure != null) {
                throw failure;
            }
        }

        @Override
        public BookRating findRating(String isbn) {
            maybeFail();
            return new BookRating(isbn, 4.7, 1520);
        }

        @Override
        public BookAvailability findAvailability(String isbn) {
            maybeFail();
            return new BookAvailability(isbn, 3, 7);
        }

        @Override
        public BookPrice findPrice(String isbn) {
            maybeFail();
            return new BookPrice(isbn, new BigDecimal("899.00"), "UAH");
        }
    }

    private final BookService books = Mockito.mock(BookService.class);
    private final FakePorts ports = new FakePorts();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders
                .standaloneSetup(new BookInfoController(new BookInfoQueryService(books, ports, ports, ports)))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        when(books.findById(1L)).thenReturn(book(1L, "9780132350884"));
    }

    private static BookDto book(Long id, String isbn) {
        BookDto dto = new BookDto();
        dto.setId(id);
        dto.setTitle("Clean Code");
        dto.setAuthor("Robert C. Martin");
        dto.setIsbn(isbn);
        return dto;
    }

    @Test
    void threeBusinessActions_returnDataFromBookInfoService() throws Exception {
        mvc.perform(get("/api/books/1/rating")).andExpect(status().isOk())
                .andExpect(jsonPath("$.average").value(4.7)).andExpect(jsonPath("$.votes").value(1520));
        mvc.perform(get("/api/books/1/availability")).andExpect(status().isOk())
                .andExpect(jsonPath("$.partnerLibraries").value(3));
        mvc.perform(get("/api/books/1/price")).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(899.00)).andExpect(jsonPath("$.currency").value("UAH"));
    }

    @Test
    void notFoundInBookInfoService_returns404() throws Exception {
        ports.failure = BookInfoNotFoundException.forIsbn("9780132350884");

        mvc.perform(get("/api/books/1/price"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(containsString("9780132350884")));
    }

    @Test
    void bookInfoServiceUnavailable_returns503WithRetryAfter() throws Exception {
        ports.failure = new BookInfoUnavailableException("book-info-service недоступний (gRPC DEADLINE_EXCEEDED)", null);

        mvc.perform(get("/api/books/1/rating"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.detail").value(containsString("недоступний")));
    }

    @Test
    void bookWithoutIsbn_returns404WithExplanation() throws Exception {
        when(books.findById(2L)).thenReturn(book(2L, null));

        mvc.perform(get("/api/books/2/availability"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(containsString("ISBN")));
    }

    @Test
    void unknownBookInCatalog_returns404() throws Exception {
        when(books.findById(99L)).thenThrow(new ResourceNotFoundException("Book with id 99 not found"));

        mvc.perform(get("/api/books/99/rating")).andExpect(status().isNotFound());
    }

    @Test
    void circuitOpen_returns503WithOwnExplanationAndRetryAfter() throws Exception {
        ports.failure = new BookInfoCircuitOpenException(15);

        mvc.perform(get("/api/books/1/price"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "15"))
                .andExpect(jsonPath("$.title").value("Circuit breaker open"))
                .andExpect(jsonPath("$.detail").value(containsString("circuit breaker")));
    }
}
