package com.example.terguun.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Байхгүй файл 500 биш 404 болохыг, бусад алдаа 500 хэвээр байхыг Spring-ийн handler сонголтоор шалгана. */
class GlobalExceptionHandlerTest {

    @RestController
    static class ThrowingController {

        @GetMapping("/missing")
        void missing() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/missing",
                    "dashboard/__next.!KGFkbWluKQ.dashboard.__PAGE__.txt");
        }

        @GetMapping("/boom")
        void boom() {
            throw new UnsupportedOperationException("boom");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void missingStaticFileIsNotFoundWithEmptyBody() throws Exception {
        mvc.perform(get("/missing"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(""));
    }

    @Test
    void otherErrorsStayInternalServerError() throws Exception {
        mvc.perform(get("/boom")).andExpect(status().isInternalServerError());
    }
}
