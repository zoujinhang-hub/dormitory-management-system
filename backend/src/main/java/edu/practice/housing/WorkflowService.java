package edu.practice.housing;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class WorkflowService {
    final HousingService base;
    final RoomApplicationRepository applications;
    final ResidenceRecordRepository residences;
    final RepairEventRepository events;
    final SiteMessageRepository messages;
    final EntityManager entities;

    WorkflowService(HousingService base, RoomApplicationRepository applications, ResidenceRecordRepository residences,
                    RepairEventRepository events, SiteMessageRepository messages, EntityManager entities) {
        this.base = base;
        this.applications = applications;
        this.residences = residences;
        this.events = events;
        this.messages = messages;
        this.entities = entities;
    }

    Account lockStudent(Long id) {
        Account student = base.accounts.findById(id).filter(a -> a.role == Role.STUDENT)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "学生不存在"));
        entities.flush();
        entities.refresh(student, LockModeType.PESSIMISTIC_WRITE);
        return student;
    }

    void ensureNoPending(Long studentId) {
        if (applications.existsByStudentIdAndStatus(studentId, ApplicationStatus.PENDING))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先处理或撤回待审批的住宿申请");
    }

    String name(Long id) {
        return id == null ? "—" : base.accounts.findById(id).map(a -> a.displayName).orElse("已删除账号");
    }

    String roomName(Long id) {
        return id == null ? "未分配" : base.rooms.findById(id).map(r -> r.building + " · " + r.number).orElse("已删除宿舍");
    }

    void notifyUser(Long recipientId, String title, String content, String targetType, Long targetId) {
        SiteMessage message = new SiteMessage();
        message.recipientId = recipientId;
        message.title = title;
        message.content = content;
        message.targetType = targetType;
        message.targetId = targetId;
        messages.save(message);
    }

    void notifyAdmins(String title, String content, String targetType, Long targetId) {
        base.accounts.findByRoleOrderByIdAsc(Role.ADMIN).stream().filter(a -> a.active)
                .forEach(a -> notifyUser(a.id, title, content, targetType, targetId));
    }

    void recordResidence(Account student, Long fromRoomId, Long toRoomId, Account operator, String reason) {
        if (Objects.equals(fromRoomId, toRoomId)) return;
        ResidenceRecord record = new ResidenceRecord();
        record.studentId = student.id;
        record.fromRoomId = fromRoomId;
        record.toRoomId = toRoomId;
        record.fromRoomName = roomName(fromRoomId);
        record.toRoomName = roomName(toRoomId);
        record.action = toRoomId == null ? ResidenceAction.CHECKOUT : fromRoomId == null ? ResidenceAction.INITIAL : ResidenceAction.MOVE;
        record.operatorId = operator.id;
        record.reason = reason;
        residences.save(record);
        notifyUser(student.id, "住宿信息已更新", record.fromRoomName + " → " + record.toRoomName, "HISTORY", record.id);
    }

    void recordRepair(Repair repair, Account operator, String note) {
        RepairEvent event = new RepairEvent();
        event.repairId = repair.id;
        event.operatorId = operator.id;
        event.status = repair.status;
        event.note = note;
        events.save(event);
    }

    void publishNotice(Notice notice) {
        base.accounts.findByRoleOrderByIdAsc(Role.STUDENT).stream().filter(a -> a.active)
                .forEach(a -> notifyUser(a.id, "新公告：" + notice.title, "点击查看公告内容。", "NOTICE", notice.id));
    }

    void changePassword(PasswordRequest request, HttpSession session) {
        Account user = base.requireUser(session);
        entities.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        if (!base.passwords.matches(request.currentPassword(), user.passwordHash))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "当前密码不正确");
        if (!request.newPassword().equals(request.confirmPassword()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "两次新密码不一致");
        if (base.passwords.matches(request.newPassword(), user.passwordHash))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "新密码不能与当前密码相同");
        base.checkPassword(request.newPassword());
        user.passwordHash = base.passwords.encode(request.newPassword());
        user.sessionVersion++;
        session.invalidate();
    }

    ApplicationView applicationView(RoomApplication item) {
        return new ApplicationView(item.id, item.studentId,
                base.accounts.findById(item.studentId).map(a -> a.username).orElse("—"), name(item.studentId),
                item.fromRoomId, roomName(item.fromRoomId), item.toRoomId, roomName(item.toRoomId), item.reason,
                item.status, name(item.reviewerId), item.reviewNote, item.createdAt, item.handledAt);
    }

    List<ApplicationView> applicationList(HttpSession session) {
        Account user = base.requireUser(session);
        return (user.role == Role.ADMIN ? applications.findAllByOrderByCreatedAtDescIdDesc()
                : applications.findByStudentIdOrderByCreatedAtDescIdDesc(user.id)).stream().map(this::applicationView).toList();
    }

    ApplicationView apply(ApplicationRequest request, HttpSession session) {
        Account user = lockStudent(base.requireStudent(session).id);
        if (!user.active) throw new ResponseStatusException(HttpStatus.CONFLICT, "账号已停用");
        ensureNoPending(user.id);
        if (Objects.equals(user.roomId, request.roomId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请选择与当前不同的宿舍");
        base.checkCapacity(request.roomId(), user.roomId);
        RoomApplication item = new RoomApplication();
        item.studentId = user.id;
        item.fromRoomId = user.roomId;
        item.toRoomId = request.roomId();
        item.reason = request.reason().strip();
        applications.save(item);
        notifyAdmins("新的住宿申请", user.displayName + " 申请入住 " + roomName(item.toRoomId), "APPLICATION", item.id);
        return applicationView(item);
    }

    ApplicationView decide(Long id, DecisionRequest request, HttpSession session) {
        Account admin = base.requireAdmin(session);
        RoomApplication item = applications.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "申请不存在"));
        Account student = lockStudent(item.studentId);
        entities.refresh(item, LockModeType.PESSIMISTIC_WRITE);
        if (item.status != ApplicationStatus.PENDING)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "申请已经处理，不能重复审批");
        if (request.approved()) {
            if (!student.active || !Objects.equals(student.roomId, item.fromRoomId))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "学生住宿信息已改变，请拒绝该申请并重新提交");
            base.checkCapacity(item.toRoomId, student.roomId);
            Long from = student.roomId;
            student.roomId = item.toRoomId;
            recordResidence(student, from, item.toRoomId, admin, item.reason);
            item.status = ApplicationStatus.APPROVED;
        } else {
            item.status = ApplicationStatus.REJECTED;
        }
        item.reviewerId = admin.id;
        item.reviewNote = request.note().strip();
        item.handledAt = LocalDateTime.now();
        notifyUser(student.id, request.approved() ? "住宿申请已通过" : "住宿申请未通过", item.reviewNote, "APPLICATION", item.id);
        return applicationView(item);
    }

    ApplicationView withdraw(Long id, HttpSession session) {
        Account user = base.requireStudent(session);
        lockStudent(user.id);
        RoomApplication item = applications.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "申请不存在"));
        entities.refresh(item, LockModeType.PESSIMISTIC_WRITE);
        if (!item.studentId.equals(user.id)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能撤回他人的申请");
        if (item.status != ApplicationStatus.PENDING) throw new ResponseStatusException(HttpStatus.CONFLICT, "只能撤回待审批的申请");
        item.status = ApplicationStatus.WITHDRAWN;
        item.handledAt = LocalDateTime.now();
        item.reviewerId = user.id;
        item.reviewNote = "学生主动撤回";
        return applicationView(item);
    }

    Repair lockRepair(Long id) {
        Repair repair = base.repairs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "报修单不存在"));
        entities.flush();
        entities.refresh(repair, LockModeType.PESSIMISTIC_WRITE);
        return repair;
    }

    RepairDetail repairDetail(Long id, HttpSession session) {
        Account user = base.requireUser(session);
        Repair repair = base.repairs.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "报修单不存在"));
        if (user.role != Role.ADMIN && !repair.studentId.equals(user.id))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能查看他人的报修详情");
        return new RepairDetail(base.repairView(repair), events.findByRepairIdOrderByCreatedAtAscIdAsc(id).stream()
                .map(e -> new RepairEventView(e.id, name(e.operatorId), e.status, e.note, e.createdAt)).toList());
    }

    RepairView reviewRepair(Long id, ReviewRequest request, HttpSession session) {
        Account user = base.requireStudent(session);
        Repair repair = lockRepair(id);
        if (!repair.studentId.equals(user.id)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能评价自己的报修");
        if (repair.status != RepairStatus.COMPLETED) throw new ResponseStatusException(HttpStatus.CONFLICT, "维修完成后才可评价");
        if (repair.rating != null) throw new ResponseStatusException(HttpStatus.CONFLICT, "该工单已经评价");
        repair.rating = request.rating();
        repair.reviewComment = request.comment() == null ? "" : request.comment().strip();
        repair.reviewedAt = LocalDateTime.now();
        recordRepair(repair, user, "学生评价：" + repair.rating + " 分。" + repair.reviewComment);
        return base.repairView(repair);
    }

    MessageView messageView(SiteMessage message) {
        return new MessageView(message.id, message.title, message.content, message.targetType, message.targetId, message.read, message.createdAt);
    }

    List<MessageView> messageList(HttpSession session) {
        Account user = base.requireUser(session);
        return messages.findByRecipientIdOrderByCreatedAtDescIdDesc(user.id).stream().map(this::messageView).toList();
    }

    MessageView readMessage(Long id, HttpSession session) {
        Account user = base.requireUser(session);
        SiteMessage message = messages.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "消息不存在"));
        if (!message.recipientId.equals(user.id)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "不能查看他人的消息");
        message.read = true;
        return messageView(message);
    }

    void readAll(HttpSession session) {
        Account user = base.requireUser(session);
        messages.findByRecipientIdOrderByCreatedAtDescIdDesc(user.id).forEach(message -> message.read = true);
    }

    List<ResidenceView> history(HttpSession session) {
        Account user = base.requireUser(session);
        return (user.role == Role.ADMIN ? residences.findAllByOrderByCreatedAtDescIdDesc()
                : residences.findByStudentIdOrderByCreatedAtDescIdDesc(user.id)).stream()
                .map(r -> new ResidenceView(r.id, r.studentId,
                        base.accounts.findById(r.studentId).map(a -> a.username).orElse("—"), name(r.studentId),
                        r.action, r.fromRoomName, r.toRoomName, name(r.operatorId), r.reason, r.createdAt)).toList();
    }

    StudentView checkout(Long id, ReasonRequest request, HttpSession session) {
        Account admin = base.requireAdmin(session);
        Account student = lockStudent(id);
        ensureNoPending(id);
        if (student.roomId == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "该学生尚未入住或已退宿");
        Long oldRoom = student.roomId;
        student.roomId = null;
        recordResidence(student, oldRoom, null, admin, request.reason().strip());
        return base.studentView(student);
    }

    StudentView changeActive(Long id, ActiveRequest request, HttpSession session) {
        base.requireAdmin(session);
        Account student = lockStudent(id);
        ensureNoPending(id);
        if (!request.active() && student.roomId != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先办理退宿，再停用账号");
        if (student.active != request.active()) {
            student.active = request.active();
            student.sessionVersion++;
        }
        return base.studentView(student);
    }

    StatisticsView statistics(HttpSession session) {
        base.requireAdmin(session);
        List<RoomView> rooms = base.rooms.findAllByOrderByBuildingAscNumberAsc().stream().map(base::roomView).toList();
        Map<String, List<RoomView>> byBuilding = new TreeMap<>();
        rooms.forEach(r -> byBuilding.computeIfAbsent(r.building(), key -> new ArrayList<>()).add(r));
        List<BuildingStats> buildings = byBuilding.entrySet().stream().map(entry -> {
            long beds = entry.getValue().stream().mapToLong(RoomView::capacity).sum();
            long occupied = entry.getValue().stream().mapToLong(RoomView::occupied).sum();
            return new BuildingStats(entry.getKey(), entry.getValue().size(), beds, occupied, beds - occupied);
        }).toList();
        List<Repair> repairs = base.repairs.findAll();
        List<MonthStats> months = new ArrayList<>();
        YearMonth now = YearMonth.now();
        for (int offset = 5; offset >= 0; offset--) {
            YearMonth month = now.minusMonths(offset);
            months.add(new MonthStats(month.toString(), repairs.stream().filter(r -> YearMonth.from(r.createdAt).equals(month)).count(),
                    repairs.stream().filter(r -> r.completedAt != null && YearMonth.from(r.completedAt).equals(month)).count()));
        }
        List<Repair> timed = repairs.stream().filter(r -> r.completedAt != null).toList();
        double average = timed.stream().mapToLong(r -> Duration.between(r.createdAt, r.completedAt).toMinutes()).average().orElse(0) / 60.0;
        List<Account> students = base.accounts.findByRoleOrderByIdAsc(Role.STUDENT);
        List<StatusStats> statuses = Arrays.stream(RepairStatus.values())
                .map(status -> new StatusStats(status, repairs.stream().filter(r -> r.status == status).count())).toList();
        return new StatisticsView(buildings, months, statuses, Math.round(average * 10) / 10.0, timed.size(),
                students.stream().filter(a -> a.active).count(), students.stream().filter(a -> !a.active).count());
    }
}
