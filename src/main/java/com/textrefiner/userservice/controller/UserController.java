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

    // 테스트용 API
    @GetMapping("/test")
    public String test() {
        return "유저 서비스 연결 성공!";
    }

    // 내 정보 조회 API
    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(@RequestHeader(USER_EMAIL_HEADER) String email) {
        return ResponseEntity.ok(userService.getUserProfile(email));
    }

    // 대화창 사용 권한 요청 API (Chat Service가 호출)
    @PostMapping("/chat-rooms/use")
    public ResponseEntity<String> useChatRoom(@RequestHeader(USER_EMAIL_HEADER) String email) {
        if (userService.useChatRoom(email)) {
            return ResponseEntity.ok("대화창 생성 허용");
        }
        // 403 Forbidden: 무료 제공량 초과
        return ResponseEntity.status(403).body("무료 대화창 제공량(4개)을 모두 소진했습니다. PRO로 업그레이드 해주세요.");
    }
}
