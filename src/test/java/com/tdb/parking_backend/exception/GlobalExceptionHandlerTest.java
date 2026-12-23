package com.tdb.parking_backend.exception;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {
    @RestController
    static class FailingController {
        @GetMapping("/failure")
        String fail() {
            throw new IllegalStateException("Internal database details");
        }
    }

    @Test
    void unexpectedFailureDoesNotExposeDetails() throws Exception {
        var mvc =
                MockMvcBuilders.standaloneSetup(new FailingController())
                        .setControllerAdvice(new GlobalExceptionHandler())
                        .build();

        mvc.perform(get("/failure"))
                .andExpect(status().isInternalServerError())
                .andExpect(
                        content()
                                .json(
                                        """
                        {"status":500,"error":"INTERNAL_ERROR","message":"An unexpected error occurred."}
                        """,
                                        JsonCompareMode.STRICT));
    }
}
