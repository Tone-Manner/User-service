package com.textrefiner.userservice.repository;

import com.textrefiner.userservice.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    /**
     * 프로필이 없으면 FREE로 생성한다. 이미 있으면 아무 것도 바꾸지 않는다.
     * 동시에 첫 요청이 여러 건 들어와도 unique 충돌 예외 없이 안전하다(MySQL 전용 문법).
     */
    @Modifying
    @Query(value = "insert into users (email, status, chat_room_count) values (:email, 'FREE', 0) "
            + "on duplicate key update email = email", nativeQuery = true)
    void insertIfAbsent(@Param("email") String email);

    /**
     * 채팅방 카운트를 limit 미만일 때만 1 증가시킨다(조건 확인과 증가가 한 문장이라 동시 요청에도 안전).
     *
     * @return 증가에 성공하면 1, 한도에 도달했거나 사용자가 없으면 0
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.chatRoomCount = u.chatRoomCount + 1 "
            + "where u.email = :email and u.chatRoomCount < :limit")
    int incrementChatRoomCountIfBelow(@Param("email") String email, @Param("limit") int limit);

    /**
     * 채팅방 카운트를 1 감소시킨다(0 아래로는 내려가지 않음).
     *
     * @return 감소했으면 1, 이미 0이거나 사용자가 없으면 0
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update User u set u.chatRoomCount = u.chatRoomCount - 1 "
            + "where u.email = :email and u.chatRoomCount > 0")
    int decrementChatRoomCountIfPositive(@Param("email") String email);
}
