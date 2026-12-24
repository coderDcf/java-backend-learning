package com.example.lesson01.web;

import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiExceptionHandlerTest {
    @Test
    void shouldNotWriteAnErrorResponseAfterClientDisconnects() throws Exception {
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new DisconnectController())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();

        mockMvc.perform(get("/test/disconnect"))
                .andExpect(status().isOk())
                .andExpect(content().string(""));
    }

    @RestController
    private static class DisconnectController {
        @GetMapping("/test/disconnect")
        void disconnect() throws AsyncRequestNotUsableException {
            throw new AsyncRequestNotUsableException("ServletOutputStream failed to write: Broken pipe");
        }
    }
}
