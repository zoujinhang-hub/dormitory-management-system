package edu.practice.housing;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.web.bind.annotation.*;

record PasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 72) String newPassword,
                       @NotBlank String confirmPassword) {}
record ApplicationRequest(@NotNull @Positive Long roomId, @NotBlank @Size(max = 500) String reason) {}
record DecisionRequest(@NotNull Boolean approved, @NotBlank @Size(max = 500) String note) {}
record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 500) String comment) {}
record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}
record ActiveRequest(@NotNull Boolean active) {}
record ApplicationView(Long id, Long studentId, String username, String studentName, Long fromRoomId, String fromRoomName,
                       Long toRoomId, String toRoomName, String reason, ApplicationStatus status, String reviewerName,
                       String reviewNote, LocalDateTime createdAt, LocalDateTime handledAt) {}
record RepairEventView(Long id, String operatorName, RepairStatus status, String note, LocalDateTime createdAt) {}
record RepairDetail(RepairView repair, List<RepairEventView> events) {}
record MessageView(Long id, String title, String content, String targetType, Long targetId, boolean read, LocalDateTime createdAt) {}
record ResidenceView(Long id, Long studentId, String username, String studentName, ResidenceAction action,
                     String fromRoomName, String toRoomName, String operatorName, String reason, LocalDateTime createdAt) {}
record BuildingStats(String building, long rooms, long beds, long occupied, long vacant) {}
record MonthStats(String month, long submitted, long completed) {}
record StatusStats(RepairStatus status, long count) {}
record StatisticsView(List<BuildingStats> buildings, List<MonthStats> months, List<StatusStats> statuses,
                      double averageHours, long timedRepairs, long activeStudents, long inactiveStudents) {}

@RestController
@RequestMapping("/api")
class WorkflowController {
    private final WorkflowService service;

    WorkflowController(WorkflowService service) { this.service = service; }

    @PatchMapping("/me/password")
    void password(@Valid @RequestBody PasswordRequest request, HttpSession session) { service.changePassword(request, session); }

    @GetMapping("/room-applications")
    List<ApplicationView> applications(HttpSession session) { return service.applicationList(session); }

    @PostMapping("/room-applications")
    ApplicationView apply(@Valid @RequestBody ApplicationRequest request, HttpSession session) { return service.apply(request, session); }

    @PatchMapping("/room-applications/{id}/decision")
    ApplicationView decide(@PathVariable Long id, @Valid @RequestBody DecisionRequest request, HttpSession session) {
        return service.decide(id, request, session);
    }

    @PatchMapping("/room-applications/{id}/withdraw")
    ApplicationView withdraw(@PathVariable Long id, HttpSession session) { return service.withdraw(id, session); }

    @GetMapping("/repairs/{id}")
    RepairDetail repairDetail(@PathVariable Long id, HttpSession session) { return service.repairDetail(id, session); }

    @PostMapping("/repairs/{id}/review")
    RepairView review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request, HttpSession session) {
        return service.reviewRepair(id, request, session);
    }

    @GetMapping("/messages")
    List<MessageView> messages(HttpSession session) { return service.messageList(session); }

    @PatchMapping("/messages/{id}/read")
    MessageView read(@PathVariable Long id, HttpSession session) { return service.readMessage(id, session); }

    @PatchMapping("/messages/read-all")
    void readAll(HttpSession session) { service.readAll(session); }

    @GetMapping("/residence-history")
    List<ResidenceView> history(HttpSession session) { return service.history(session); }

    @PostMapping("/students/{id}/checkout")
    StudentView checkout(@PathVariable Long id, @Valid @RequestBody ReasonRequest request, HttpSession session) {
        return service.checkout(id, request, session);
    }

    @PatchMapping("/students/{id}/active")
    StudentView active(@PathVariable Long id, @Valid @RequestBody ActiveRequest request, HttpSession session) {
        return service.changeActive(id, request, session);
    }

    @GetMapping("/statistics")
    StatisticsView statistics(HttpSession session) { return service.statistics(session); }
}
