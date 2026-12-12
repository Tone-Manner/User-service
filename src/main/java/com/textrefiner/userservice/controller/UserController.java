package com.textrefiner.userservice.controller;

import com.textrefiner.userservice.dto.UserProfileResponse;
import com.textrefiner.userservice.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    // gateway가 JWT 검증 후 주입하는 헤더
    private static final String USER_EMAIL_HEADER = "X-User-Email";

    private final UserService userService;


    // 내 정보 조회 API
    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(@RequestHeader(USER_EMAIL_HEADER) String email) {
        return ResponseEntity.ok(userService.getUserProfile(email));
    }
}
