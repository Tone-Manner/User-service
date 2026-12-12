package com.textrefiner.userservice.service;

import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.entity.UserStatus;
import com.textrefiner.userservice.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 프로필 지연 생성 단위 테스트(DB 없이 실행). 동시성은 UserQuotaConcurrencyTest가 실제 DB로 검증한다. */
class UserServiceTest {

    private static final String EMAIL = "me@example.com";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService service = new UserService(userRepository);

    private User user() {
        User user = new User();
        user.setEmail(EMAIL);
        user.setStatus(UserStatus.FREE);
        return user;
    }

    @Test
    @DisplayName("프로필은 insert-if-absent로 먼저 만든 뒤 조회한다(동시 최초 요청 대비)")
    void profileIsInsertedIfAbsentBeforeLookup() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user()));

        service.getUserProfile(EMAIL);

        InOrder order = inOrder(userRepository);
        order.verify(userRepository).insertIfAbsent(EMAIL);
        order.verify(userRepository).findByEmail(EMAIL);
    }

    @Test
    @DisplayName("insert 후에도 프로필이 조회되지 않으면 서버 오류로 처리한다")
    void missingProfileAfterInsertIsAnError() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUserProfile(EMAIL)).isInstanceOf(IllegalStateException.class);
    }
}
