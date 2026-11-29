package edu.practice.housing;

import jakarta.persistence.*;
import java.time.LocalDateTime;

enum ApplicationStatus { PENDING, APPROVED, REJECTED, WITHDRAWN }
enum ResidenceAction { INITIAL, MOVE, CHECKOUT }

@Entity
@Table(name = "room_applications")
class RoomApplication {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false)
    Long studentId;
    Long fromRoomId;
    @Column(nullable = false)
    Long toRoomId;
    @Column(nullable = false, length = 500)
    String reason;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    ApplicationStatus status = ApplicationStatus.PENDING;
    Long reviewerId;
    @Column(length = 500)
    String reviewNote;
    @Column(nullable = false)
    LocalDateTime createdAt = LocalDateTime.now();
    LocalDateTime handledAt;
}

@Entity
@Table(name = "residence_records")
class ResidenceRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false)
    Long studentId;
    Long fromRoomId;
    Long toRoomId;
    String fromRoomName;
    String toRoomName;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    ResidenceAction action;
    @Column(nullable = false)
    Long operatorId;
    @Column(length = 500)
    String reason;
    @Column(nullable = false)
    LocalDateTime createdAt = LocalDateTime.now();
}

@Entity
@Table(name = "repair_events")
class RepairEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false)
    Long repairId;
    @Column(nullable = false)
    Long operatorId;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    RepairStatus status;
    @Column(nullable = false, length = 1000)
    String note;
    @Column(nullable = false)
    LocalDateTime createdAt = LocalDateTime.now();
}

@Entity
@Table(name = "site_messages")
class SiteMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;
    @Column(nullable = false)
    Long recipientId;
    @Column(nullable = false)
    String title;
    @Column(nullable = false, length = 1200)
    String content;
    @Column(nullable = false)
    String targetType;
    @Column(nullable = false)
    Long targetId;
    @Column(name = "is_read", nullable = false)
    boolean read;
    @Column(nullable = false)
    LocalDateTime createdAt = LocalDateTime.now();
}
