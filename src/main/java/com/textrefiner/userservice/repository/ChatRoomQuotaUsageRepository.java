package com.textrefiner.userservice.repository;

import com.textrefiner.userservice.entity.ChatRoomQuotaUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChatRoomQuotaUsageRepository extends JpaRepository<ChatRoomQuotaUsage, Long> {

    Optional<ChatRoomQuotaUsage> findByRoomId(Long roomId);

    /**
     * 같은 roomId 기록이 없을 때만 넣는다(MySQL 전용 INSERT IGNORE).
     * IGNORE는 중복 키 외의 데이터 오류도 경고로 넘기지만, 모든 컬럼을 명시하므로 실제 영향은 중복 키 무시뿐이다.
     *
     * @return 새로 넣었으면 1, 이미 있어서 무시했으면 0
     */
    @Modifying
    @Query(value = "insert ignore into chat_room_quota_usage (room_id, email, counted, created_at) "
            + "values (:roomId, :email, :counted, now(6))", nativeQuery = true)
    int insertIfAbsent(@Param("roomId") Long roomId, @Param("email") String email, @Param("counted") boolean counted);

    /** @return 삭제했으면 1, 이미 없으면 0 (동시 반환 요청 중 하나만 1을 받는다) */
    @Modifying
    @Query("delete from ChatRoomQuotaUsage u where u.id = :id")
    int deleteByUsageId(@Param("id") Long id);
}
