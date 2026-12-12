package com.textrefiner.userservice.service;

import com.textrefiner.userservice.entity.ChatRoomQuotaUsage;
import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.entity.UserStatus;
import com.textrefiner.userservice.repository.ChatRoomQuotaUsageRepository;
import com.textrefiner.userservice.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 쿼터 확보/반환의 분기 로직 단위 테스트(DB 없이 실행). */
class ChatRoomQuotaServiceTest {

    private static final String EMAIL = "me@example.com";
    private static final long ROOM = 10L;

    private final UserService userService = mock(UserService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final ChatRoomQuotaUsageRepository usageRepository = mock(ChatRoomQuotaUsageRepository.class);
    private final ChatRoomQuotaService service =
            new ChatRoomQuotaService(userService, userRepository, usageRepository);

    private User user(UserStatus status) {
        User user = new User();
        user.setEmail(EMAIL);
        user.setStatus(status);
        when(userService.getOrCreate(EMAIL)).thenReturn(user);
        return user;
    }

    private ChatRoomQuotaUsage usage(String email, boolean counted) {
        ChatRoomQuotaUsage usage = new ChatRoomQuotaUsage();
        ReflectionTestUtils.setField(usage, "id", 99L);
        ReflectionTestUtils.setField(usage, "roomId", ROOM);
        ReflectionTestUtils.setField(usage, "email", email);
        ReflectionTestUtils.setField(usage, "counted", counted);
        return usage;
    }

    // ---- reserve ----

    @Test
    @DisplayName("FREE 회원이 한도 미만이면 카운트를 올리고 기록을 남긴다")
    void freeUnderLimitReserves() {
        user(UserStatus.FREE);
        when(userRepository.incrementChatRoomCountIfBelow(EMAIL, 4)).thenReturn(1);
        when(usageRepository.insertIfAbsent(ROOM, EMAIL, true)).thenReturn(1);

        assertThat(service.reserve(EMAIL, ROOM)).isTrue();
    }

    @Test
    @DisplayName("FREE 회원이 한도에 도달하면 거절되고 기록도 남기지 않는다")
    void freeAtLimitIsRejected() {
        user(UserStatus.FREE);
        when(userRepository.incrementChatRoomCountIfBelow(EMAIL, 4)).thenReturn(0);

        assertThat(service.reserve(EMAIL, ROOM)).isFalse();

        verify(usageRepository, never()).insertIfAbsent(anyLong(), anyString(), anyBoolean());
    }

    @Test
    @DisplayName("PRO 회원은 카운트를 올리지 않고 counted=false 기록만 남긴다")
    void proReservesWithoutCounting() {
        user(UserStatus.PRO);
        when(usageRepository.insertIfAbsent(ROOM, EMAIL, false)).thenReturn(1);

        assertThat(service.reserve(EMAIL, ROOM)).isTrue();

        verify(userRepository, never()).incrementChatRoomCountIfBelow(anyString(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("같은 방에 대한 재요청은 카운트를 또 올리지 않고 성공한다(멱등)")
    void reserveIsIdempotentForSameRoom() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage(EMAIL, true)));

        assertThat(service.reserve(EMAIL, ROOM)).isTrue();

        verify(userRepository, never()).incrementChatRoomCountIfBelow(anyString(), org.mockito.ArgumentMatchers.anyInt());
        verify(usageRepository, never()).insertIfAbsent(anyLong(), anyString(), anyBoolean());
    }

    @Test
    @DisplayName("다른 사용자의 방 번호에 대한 확보 요청은 거절된다")
    void reserveForOthersRoomIsRejected() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage("other@example.com", true)));

        assertThat(service.reserve(EMAIL, ROOM)).isFalse();
    }

    @Test
    @DisplayName("동시 요청으로 기록 삽입이 무시되면(0) 방금 올린 카운트를 되돌린다")
    void concurrentDuplicateInsertRollsBackCount() {
        user(UserStatus.FREE);
        when(userRepository.incrementChatRoomCountIfBelow(EMAIL, 4)).thenReturn(1);
        when(usageRepository.insertIfAbsent(ROOM, EMAIL, true)).thenReturn(0);
        when(usageRepository.findByRoomId(ROOM))
                .thenReturn(Optional.empty())              // 처음 확인 시점엔 없었음
                .thenReturn(Optional.of(usage(EMAIL, true))); // 그 사이 다른 요청이 넣음

        assertThat(service.reserve(EMAIL, ROOM)).isTrue();

        verify(userRepository).decrementChatRoomCountIfPositive(EMAIL);
    }

    // ---- release ----

    @Test
    @DisplayName("counted=true 기록을 반환하면 기록을 삭제하고 카운트를 1 감소시킨다")
    void releaseCountedDecrements() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage(EMAIL, true)));
        when(usageRepository.deleteByUsageId(99L)).thenReturn(1);

        service.release(EMAIL, ROOM);

        verify(userRepository).decrementChatRoomCountIfPositive(EMAIL);
    }

    @Test
    @DisplayName("counted=false(PRO가 만든 방) 기록을 반환해도 카운트는 줄이지 않는다")
    void releaseUncountedDoesNotDecrement() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage(EMAIL, false)));
        when(usageRepository.deleteByUsageId(99L)).thenReturn(1);

        service.release(EMAIL, ROOM);

        verify(userRepository, never()).decrementChatRoomCountIfPositive(anyString());
    }

    @Test
    @DisplayName("기록이 없거나 이미 반환됐으면 아무 일도 하지 않는다(멱등)")
    void releaseWithoutUsageIsNoOp() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.empty());

        service.release(EMAIL, ROOM);

        verify(usageRepository, never()).deleteByUsageId(anyLong());
        verify(userRepository, never()).decrementChatRoomCountIfPositive(anyString());
    }

    @Test
    @DisplayName("동시 반환 요청에서 삭제에 실패(0)한 쪽은 카운트를 줄이지 않는다")
    void losingConcurrentReleaseDoesNotDecrement() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage(EMAIL, true)));
        when(usageRepository.deleteByUsageId(99L)).thenReturn(0);

        service.release(EMAIL, ROOM);

        verify(userRepository, never()).decrementChatRoomCountIfPositive(anyString());
    }

    @Test
    @DisplayName("다른 사용자의 방 쿼터는 반환할 수 없다")
    void cannotReleaseOthersRoom() {
        when(usageRepository.findByRoomId(ROOM)).thenReturn(Optional.of(usage("other@example.com", true)));

        service.release(EMAIL, ROOM);

        verify(usageRepository, never()).deleteByUsageId(anyLong());
        verify(userRepository, never()).decrementChatRoomCountIfPositive(anyString());
    }
}
