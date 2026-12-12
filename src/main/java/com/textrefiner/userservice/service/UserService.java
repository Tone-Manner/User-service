package com.textrefiner.userservice.service;

import com.textrefiner.userservice.dto.UserProfileResponse;
import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자 프로필 담당. 인증(회원가입, 로그인, JWT 발급)은 auth-service가 전담하며,
 * 이 서비스는 gateway가 검증한 이메일을 키로 프로필을 지연 생성(lazy create)한다.
 * 채팅방 쿼터는 {@link ChatRoomQuotaService}가 담당한다.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    // 프로필이 없으면 FREE로 만든 뒤 조회한다 (동시 최초 요청에도 안전한 insert-if-absent)
    public User getOrCreate(String email) {
        userRepository.insertIfAbsent(email);
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("프로필 생성에 실패했습니다."));
    }

    // 내 정보 조회 (마이페이지)
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public UserProfileResponse getUserProfile(String email) {
        return new UserProfileResponse(getOrCreate(email));
    }
}
