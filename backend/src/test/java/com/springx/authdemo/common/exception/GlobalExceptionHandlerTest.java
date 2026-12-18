package com.springx.authdemo.common.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void malformedJsonReturnsBadRequest() throws Exception {
        mvc.perform(post("/test").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unexpectedFailureHidesInternalDetails(CapturedOutput output) throws Exception {
        mvc.perform(post("/test").header("Authorization", "Bearer sensitive-test-token")
                        .contentType(MediaType.APPLICATION_JSON).content("1"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.trace").doesNotExist());

        assertThat(output.getAll())
                .contains("Unexpected request failure of type java.lang.IllegalStateException")
                .doesNotContain("Internal details", "sensitive-test-token");
    }

    @RestController
    static class TestController {
        @PostMapping("/test")
        void fail(@RequestBody Integer number) {
            throw new IllegalStateException("Internal details");
        }
    }
}
