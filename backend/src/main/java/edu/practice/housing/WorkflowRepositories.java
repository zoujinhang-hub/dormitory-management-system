package edu.practice.housing;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface RoomApplicationRepository extends JpaRepository<RoomApplication, Long> {
    List<RoomApplication> findAllByOrderByCreatedAtDescIdDesc();
    List<RoomApplication> findByStudentIdOrderByCreatedAtDescIdDesc(Long studentId);
    boolean existsByStudentIdAndStatus(Long studentId, ApplicationStatus status);
    boolean existsByStudentId(Long studentId);
    boolean existsByFromRoomIdOrToRoomId(Long fromRoomId, Long toRoomId);
}

interface ResidenceRecordRepository extends JpaRepository<ResidenceRecord, Long> {
    List<ResidenceRecord> findAllByOrderByCreatedAtDescIdDesc();
    List<ResidenceRecord> findByStudentIdOrderByCreatedAtDescIdDesc(Long studentId);
    boolean existsByStudentId(Long studentId);
    boolean existsByFromRoomIdOrToRoomId(Long fromRoomId, Long toRoomId);
}

interface RepairEventRepository extends JpaRepository<RepairEvent, Long> {
    List<RepairEvent> findByRepairIdOrderByCreatedAtAscIdAsc(Long repairId);
}

interface SiteMessageRepository extends JpaRepository<SiteMessage, Long> {
    List<SiteMessage> findByRecipientIdOrderByCreatedAtDescIdDesc(Long recipientId);
}
