package com.textrefiner.userservice.controller;

import com.textrefiner.userservice.exception.GlobalExceptionHandler;
import com.textrefiner.userservice.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** {status, message} 에러 형식 테스트. */
class UserControllerErrorFormatTest {

    private final UserService userService = mock(UserService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UserController(userService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("헤더 누락은 400, 예상하지 못한 오류는 내부 메시지를 숨긴 500이다")
    void errorFormat() throws Exception {
        mvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(userService.getUserProfile(any())).thenThrow(new IllegalStateException("table users 오류"));
        mvc.perform(get("/api/v1/users/me").header("X-User-Email", "me@example.com"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("서버 내부 오류가 발생했습니다."));
    }
}
