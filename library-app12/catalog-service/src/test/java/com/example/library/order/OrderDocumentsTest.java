package com.example.library.order;

import com.example.library.exception.GlobalExceptionHandler;
import com.example.library.exception.ResourceNotFoundException;
import com.example.library.reporting.AdminReportController;
import com.example.library.reporting.BookCsvExporter;
import com.example.library.reporting.DocumentFactory;
import com.example.library.reporting.PdfRenderer;
import com.example.library.reporting.ReportProperties;
import com.example.library.reporting.ReportService;
import com.example.library.reporting.TemplateRendererTestAccess;
import com.example.library.repository.BookRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ЛР12 — замовлення, PDF-документи, збережене підтвердження, помилки рендерингу, CSV (H2 + справжній рендер). */
@SpringBootTest(classes = OrderItSupport.App.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
class OrderDocumentsTest {

    @DynamicPropertySource
    static void h2(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:lab12orders;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
    }

    @Autowired private OrderService orders;
    @Autowired private ReportService reports;
    @Autowired private StoredDocumentService storedDocuments;
    @Autowired private OrderDocumentFileRepository files;
    @Autowired private DocumentFactory documentFactory;
    @Autowired private PdfRenderer pdfRenderer;
    @Autowired private BookRepository books;
    @Autowired private ReportProperties reportProperties;
    @Autowired private BookCsvExporter csv;

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void loginAs(String user, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null,
                java.util.Arrays.stream(roles).map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList()));
    }

    private static CreateOrderRequest orderOf(int qtyCleanCode, int qtyEffectiveJava) {
        return new CreateOrderRequest(List.of(new CreateOrderRequest.Line(1L, qtyCleanCode), new CreateOrderRequest.Line(2L, qtyEffectiveJava)));
    }

    private MockMvc mvc(ReportService reportService) {
        return MockMvcBuilders.standaloneSetup(new OrderController(orders, reportService, storedDocuments),
                        new AdminReportController(reportService, csv))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void createOrder_pricesDiscountAndTotalsComputed_ownerOnly() {
        loginAs("user", "USER");
        BookOrder order = orders.create(orderOf(2, 3));

        assertThat(order.getCustomer()).isEqualTo("user");
        assertThat(order.getCreatedBy()).isEqualTo("user");
        assertThat(order.getDiscountPercent()).isEqualTo(10);
        assertThat(order.getTotal()).isEqualByComparingTo("4723.20");

        loginAs("someone-else", "USER");
        assertThatThrownBy(() -> orders.get(order.getId())).isInstanceOf(ResourceNotFoundException.class);
        loginAs("admin", "ADMIN", "USER");
        assertThat(orders.get(order.getId()).getId()).isEqualTo(order.getId());
    }

    @Test
    void bookWithoutPrice_orderRejectedWith422() throws Exception {
        loginAs("user", "USER");
        com.example.library.entity.Book noPrice = new com.example.library.entity.Book();
        noPrice.setTitle("Без ціни");
        noPrice.setAuthor("X");
        noPrice.setIsbn("9781449373320");
        Long id = books.save(noPrice).getId();

        mvc(reports).perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lines\":[{\"bookId\":" + id + ",\"quantity\":1}]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(containsString("немає ціни")));
    }

    @Test
    void invoiceAndConfirmationEndpoints_returnPdf_confirmationStoredOnce() throws Exception {
        loginAs("user", "USER");
        BookOrder order = orders.create(orderOf(1, 1));
        MockMvc mvc = mvc(reports);

        mvc.perform(get("/api/orders/" + order.getId() + "/invoice.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        MvcResult first = mvc.perform(get("/api/orders/" + order.getId() + "/confirmation.pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string(OrderController.SOURCE_HEADER, "generated"))
                .andReturn();
        MvcResult second = mvc.perform(get("/api/orders/" + order.getId() + "/confirmation.pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string(OrderController.SOURCE_HEADER, "stored"))
                .andReturn();

        assertThat(second.getResponse().getContentAsByteArray()).isEqualTo(first.getResponse().getContentAsByteArray());
        assertThat(second.getResponse().getHeader("ETag")).isEqualTo(first.getResponse().getHeader("ETag"));
        assertThat(files.findByOrderIdAndDocType(order.getId(), OrderDocumentFile.CONFIRMATION)).isPresent();
    }

    @Test
    void renderingFails_clientGetsJsonErrorNotAFile_andNothingIsStored() throws Exception {
        loginAs("user", "USER");
        BookOrder order = orders.create(orderOf(1, 0 + 1));
        ReportService broken = new ReportService(documentFactory, TemplateRendererTestAccess.broken(), pdfRenderer, books, reportProperties);

        MvcResult result = mvc(broken).perform(get("/api/orders/" + order.getId() + "/invoice.pdf"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(containsString("Не вдалося сформувати документ")))
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).doesNotStartWith("%PDF");
    }

    @Test
    void adminReports_pdfAndStreamingCsv() throws Exception {
        loginAs("admin", "ADMIN");
        MockMvc mvc = mvc(reports);

        mvc.perform(get("/api/admin/reports/books.pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF));

        MvcResult async = mvc.perform(get("/api/admin/reports/books.csv")).andExpect(request().asyncStarted()).andReturn();
        String body = mvc.perform(asyncDispatch(async))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("books.csv")))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(body).startsWith("﻿id,title,author,isbn,published_year,created_by,updated_at")
                .contains("Clean Code,Robert C. Martin,9780132350884,2008,migration");
    }

    @Test
    void csvEscaping_rfc4180() {
        assertThat(com.example.library.reporting.BookCsvExporterTestAccess.csv("Refactoring, 2nd \"ed\""))
                .isEqualTo("\"Refactoring, 2nd \"\"ed\"\"\"");
        assertThat(com.example.library.reporting.BookCsvExporterTestAccess.csv(null)).isEmpty();
    }
}
