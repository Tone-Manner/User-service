package com.textrefiner.userservice.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 채팅방 하나가 쿼터를 사용 중이라는 기록. roomId가 unique라서 같은 방에 대한 쿼터 확보/반환을 멱등하게 만든다.
 * (응답 유실로 같은 요청을 다시 보내거나 보상 호출을 해도 카운트가 중복 증가/감소하지 않는다.)
 */
@Entity
@Table(name = "chat_room_quota_usage")
@Getter
@NoArgsConstructor
public class ChatRoomQuotaUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_id", nullable = false, unique = true)
    private Long roomId;

    @Column(name = "email", nullable = false)
    private String email;

    // true면 이 기록 때문에 FREE 카운트가 1 증가했다는 뜻(PRO 회원이 만든 방은 false). 반환 시 감소 여부를 정한다
    @Column(name = "counted", nullable = false)
    private boolean counted;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
