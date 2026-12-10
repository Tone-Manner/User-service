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

    private final UserRepository userRepository;

    // 프로필이 없으면 FREE 상태로 새로 만든다
    private User getOrCreate(String email) {
        return userRepository.findByEmail(email).orElseGet(() -> {
            User user = new User();
            user.setEmail(email);
            return userRepository.save(user);
        });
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

        // 무료 회원(FREE)이면 4개 미만일 때만 허용 -> 카운트 +1 (변경 감지로 자동 반영)
        if (user.getChatRoomCount() < 4) {
            user.setChatRoomCount(user.getChatRoomCount() + 1);
            return true;
        }

        // 무료 회원인데 이미 4개를 다 썼다면 거절 (결제 유도 트리거)
        return false;
    }
}
