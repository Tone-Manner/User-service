package com.textrefiner.userservice.service;

import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.entity.UserStatus;
import com.textrefiner.userservice.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 쿼터 로직 단위 테스트(DB 없이 실행).
 * 동시성 자체는 DB의 단일 UPDATE 문이 보장하므로, 여기서는 서비스가 그 쿼리를 올바르게 사용하는지 검증한다.
 */
class UserServiceTest {

    private static final String EMAIL = "me@example.com";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService service = new UserService(userRepository);

    private User user(UserStatus status) {
        User user = new User();
        user.setEmail(EMAIL);
        user.setStatus(status);
        return user;
    }

    @Test
    @DisplayName("FREE 회원은 한도 미만이면 허용된다(원자적 증가 쿼리가 1을 반환)")
    void freeUserUnderLimitIsAllowed() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(UserStatus.FREE)));
        when(userRepository.incrementChatRoomCountIfBelow(EMAIL, 4)).thenReturn(1);

        assertThat(service.useChatRoom(EMAIL)).isTrue();
    }

    @Test
    @DisplayName("FREE 회원은 한도에 도달하면 거절된다(원자적 증가 쿼리가 0을 반환)")
    void freeUserAtLimitIsRejected() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(UserStatus.FREE)));
        when(userRepository.incrementChatRoomCountIfBelow(EMAIL, 4)).thenReturn(0);

        assertThat(service.useChatRoom(EMAIL)).isFalse();
    }

    @Test
    @DisplayName("PRO 회원은 카운트를 증가시키지 않고 항상 허용된다")
    void proUserIsAlwaysAllowedWithoutIncrement() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(UserStatus.PRO)));

        assertThat(service.useChatRoom(EMAIL)).isTrue();

        verify(userRepository, never()).incrementChatRoomCountIfBelow(anyString(), anyInt());
    }

    @Test
    @DisplayName("프로필은 insert-if-absent로 먼저 만든 뒤 조회한다(동시 최초 요청 대비)")
    void profileIsInsertedIfAbsentBeforeLookup() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user(UserStatus.FREE)));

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
