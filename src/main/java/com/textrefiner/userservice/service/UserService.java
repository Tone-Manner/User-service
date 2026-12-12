package com.textrefiner.userservice.service;

import com.textrefiner.userservice.dto.UserProfileResponse;
import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.entity.UserStatus;
import com.textrefiner.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 프로필/요금제 담당. 인증(회원가입, 로그인, JWT 발급)은 auth-service가 전담하며,
 * 이 서비스는 gateway가 검증한 이메일을 키로 프로필을 지연 생성(lazy create)한다.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    // 무료(FREE) 회원이 만들 수 있는 채팅방 수
    static final int FREE_CHAT_ROOM_LIMIT = 4;

    private final UserRepository userRepository;

    // 프로필이 없으면 FREE로 만든 뒤 조회한다 (동시 최초 요청에도 안전한 insert-if-absent)
    private User getOrCreate(String email) {
        userRepository.insertIfAbsent(email);
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("프로필 생성에 실패했습니다."));
    }

    // 내 정보 조회 (마이페이지)
    @Transactional
    public UserProfileResponse getUserProfile(String email) {
        return new UserProfileResponse(getOrCreate(email));
    }

    // 대화창 생성 권한 확인 및 카운트 증가 (핵심 수익 모델)
    @Transactional
    public boolean useChatRoom(String email) {
        User user = getOrCreate(email);

        // 유료 회원(PRO)이면 패스 (카운트 증가 안 함)
        if (user.getStatus() == UserStatus.PRO) {
            return true;
        }

        // 무료 회원(FREE)은 한도 미만일 때만 증가. 확인과 증가를 DB가 한 문장으로 처리하므로
        // 동시에 여러 요청이 와도 한도(4개)를 넘길 수 없다. 거절이면 결제 유도 트리거.
        return userRepository.incrementChatRoomCountIfBelow(email, FREE_CHAT_ROOM_LIMIT) == 1;
    }
}
