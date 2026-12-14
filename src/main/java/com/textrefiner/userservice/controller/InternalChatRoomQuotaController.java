package com.textrefiner.userservice.controller;

import com.textrefiner.userservice.dto.ErrorResponse;
import com.textrefiner.userservice.service.ChatRoomQuotaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * chat-service 전용 내부 API. gateway에는 이 경로로 가는 라우트가 없어서 외부에서 호출할 수 없다
 * (gateway 라우트는 /api/v1/** 만 정의). 이 경로를 gateway 라우트에 추가하면 사용자가 쿼터를 직접 조작할 수 있으니 추가하지 말 것.
 */
@RestController
@RequestMapping("/internal/chat-rooms/{roomId}/quota")
@RequiredArgsConstructor
public class InternalChatRoomQuotaController {

    private static final String USER_EMAIL_HEADER = "X-User-Email";

    private final ChatRoomQuotaService quotaService;

    // 쿼터 확보 (멱등). 무료 한도 초과면 403
    @PostMapping
    public ResponseEntity<?> reserve(@PathVariable("roomId") Long roomId,
                                     @RequestHeader(USER_EMAIL_HEADER) String email) {
        if (quotaService.reserve(email, roomId)) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.status(403)
                .body(new ErrorResponse(403, "무료 대화창 제공량(4개)을 모두 소진했습니다. 사용하지 않는 대화창을 삭제하거나 PRO로 업그레이드 해주세요."));
    }

    // 쿼터 반환 (멱등)
    @DeleteMapping
    public ResponseEntity<Void> release(@PathVariable("roomId") Long roomId,
                                        @RequestHeader(USER_EMAIL_HEADER) String email) {
        quotaService.release(email, roomId);
        return ResponseEntity.noContent().build();
    }
}
