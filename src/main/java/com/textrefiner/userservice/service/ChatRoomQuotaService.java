package com.textrefiner.userservice.service;

import com.textrefiner.userservice.entity.ChatRoomQuotaUsage;
import com.textrefiner.userservice.entity.User;
import com.textrefiner.userservice.entity.UserStatus;
import com.textrefiner.userservice.repository.ChatRoomQuotaUsageRepository;
import com.textrefiner.userservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 채팅방 쿼터 확보/반환. chat-service가 방 생성/삭제 때 호출한다.
 *
 * 트랜잭션은 READ_COMMITTED다. MySQL 기본(REPEATABLE READ)에서는 먼저 읽은 스냅샷에 다른 요청이 방금 커밋한 행이 보이지 않아
 * "insert는 중복으로 감지되는데 바로 이어진 select에는 안 보이는" 문제가 동시 요청에서 실제로 발생했다.
 *
 * 두 연산 모두 roomId 기준으로 멱등하다. 그래서 응답이 유실되거나 보상 호출이 중복되어도
 * 카운트가 한 방당 정확히 +1/-1만 반영된다. 한도 검사와 증가는 DB의 단일 UPDATE 문이라 동시 요청에도 안전하다.
 */
@Service
@RequiredArgsConstructor
public class ChatRoomQuotaService {

    // 무료(FREE) 회원이 만들 수 있는 채팅방 수
    static final int FREE_CHAT_ROOM_LIMIT = 4;

    private final UserService userService;
    private final UserRepository userRepository;
    private final ChatRoomQuotaUsageRepository usageRepository;

    /**
     * roomId에 대한 쿼터를 확보한다.
     *
     * @return 확보했거나 이미 확보된 방이면 true, 무료 한도를 넘었거나 다른 사용자의 방 번호면 false
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean reserve(String email, Long roomId) {
        // 같은 방에 대해 이미 확보된 경우(재시도) → 카운트를 또 올리지 않고 성공 처리
        var existing = usageRepository.findByRoomId(roomId);
        if (existing.isPresent()) {
            return existing.get().getEmail().equals(email);
        }

        User user = userService.getOrCreate(email);
        boolean counted = user.getStatus() != UserStatus.PRO;

        // 무료 회원: 한도 미만일 때만 +1 (확인과 증가가 한 문장). 거절이면 결제 유도 트리거
        if (counted && userRepository.incrementChatRoomCountIfBelow(email, FREE_CHAT_ROOM_LIMIT) == 0) {
            return false;
        }

        // 기록 저장. 동시에 같은 roomId 요청이 앞서 들어갔다면 0이 반환되므로 방금 올린 카운트를 되돌린다
        if (usageRepository.insertIfAbsent(roomId, email, counted) == 0) {
            if (counted) {
                userRepository.decrementChatRoomCountIfPositive(email);
            }
            return usageRepository.findByRoomId(roomId).map(u -> u.getEmail().equals(email)).orElse(false);
        }
        return true;
    }

    /** roomId의 쿼터를 반환한다. 기록이 없거나 이미 반환됐으면 아무 일도 하지 않는다(멱등). */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void release(String email, Long roomId) {
        ChatRoomQuotaUsage usage = usageRepository.findByRoomId(roomId).orElse(null);
        if (usage == null || !usage.getEmail().equals(email)) {
            return;
        }
        // 동시 반환 요청 중 삭제에 성공한(1을 받은) 한 건만 카운트를 감소시킨다
        if (usageRepository.deleteByUsageId(usage.getId()) == 1 && usage.isCounted()) {
            userRepository.decrementChatRoomCountIfPositive(email);
        }
    }
}
