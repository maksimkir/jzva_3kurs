package com.example.bookinfo;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** ЛР9 — REST-спосіб доступу: JSON з DTO контракту і 404 для невідомого ISBN. */
class BookInfoControllerTest {

    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new BookInfoController(new BookInfoService(new BookInfoCatalog(), new LatencySimulator(0))))
            .build();

    @Test
    void rating_knownIsbn_returnsJson() throws Exception {
        mvc.perform(get("/api/book-info/9780132350884/rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isbn").value("9780132350884"))
                .andExpect(jsonPath("$.average").value(4.7))
                .andExpect(jsonPath("$.votes").value(1520));
    }

    @Test
    void availabilityAndPrice_knownIsbn_returnJson() throws Exception {
        mvc.perform(get("/api/book-info/9780134685991/availability"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partnerLibraries").value(2));
        mvc.perform(get("/api/book-info/9780134685991/price"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(1150.00))
                .andExpect(jsonPath("$.currency").value("UAH"));
    }

    @Test
    void unknownIsbn_returns404WithExplanation() throws Exception {
        mvc.perform(get("/api/book-info/0000000000/price"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value(containsString("0000000000")));
    }
}
