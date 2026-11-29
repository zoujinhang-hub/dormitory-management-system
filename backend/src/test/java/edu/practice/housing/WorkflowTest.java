package edu.practice.housing;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkflowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired RoomRepository rooms;
    @Autowired RepairRepository repairs;
    @Autowired RoomApplicationRepository applications;
    @Autowired ResidenceRecordRepository residences;
    @Autowired SiteMessageRepository messages;

    private MockHttpSession login(String username, String password) throws Exception {
        HttpSession session = mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
        return (MockHttpSession) session;
    }

    private Account student() { return accounts.findByUsername("2026001").orElseThrow(); }
    private long id(MvcResult result) throws Exception { return json.readTree(result.getResponse().getContentAsString()).path("id").asLong(); }
    private Room target() { return rooms.save(new Room("申请测试楼", "901", 1)); }
    private long apply(MockHttpSession session, Long roomId) throws Exception {
        return id(mvc.perform(post("/api/room-applications").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ApplicationRequest(roomId, "调整住宿安排"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING")).andReturn());
    }
    private long createRepair(MockHttpSession session) throws Exception {
        return id(mvc.perform(post("/api/repairs").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new RepairRequest("测试水龙头", RepairCategory.WATER_ELECTRIC))))
                .andExpect(status().isOk()).andReturn());
    }
    private void decision(MockHttpSession admin, long id, boolean approved) throws Exception {
        mvc.perform(patch("/api/room-applications/{id}/decision", id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new DecisionRequest(approved, approved ? "同意申请" : "暂不符合安排"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(approved ? "APPROVED" : "REJECTED"));
    }

    @ParameterizedTest
    @CsvSource({"admin, Admin123!", "2026001, Student123!"})
    void changingPasswordInvalidatesAllOldSessions(String username, String password) throws Exception {
        MockHttpSession first = login(username, password);
        MockHttpSession second = login(username, password);
        mvc.perform(patch("/api/me/password").session(first).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new PasswordRequest(password, "Changed123!", "Changed123!"))))
                .andExpect(status().isOk());
        assertTrue(first.isInvalid());
        mvc.perform(get("/api/me").session(second)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new LoginRequest(username, password)))).andExpect(status().isUnauthorized());
        MockHttpSession changed = login(username, "Changed123!");
        mvc.perform(get("/api/me").session(changed)).andExpect(status().isOk());
    }

    @Test
    void invalidPasswordChangesLeavePasswordAndSessionValid() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        for (PasswordRequest request : new PasswordRequest[] {
                new PasswordRequest("wrong", "Changed123!", "Changed123!"),
                new PasswordRequest("Student123!", "Changed123!", "Different123!"),
                new PasswordRequest("Student123!", "Student123!", "Student123!"),
                new PasswordRequest("Student123!", "short", "short"),
                new PasswordRequest("Student123!", "中".repeat(30), "中".repeat(30))}) {
            mvc.perform(patch("/api/me/password").session(session).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(request))).andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk());
        login("2026001", "Student123!");
    }

    @Test
    void approvalMovesStudentAndPreservesHistoricalRepairs() throws Exception {
        MockHttpSession student = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        Long oldRoom = student().roomId;
        Repair oldRepair = repairs.findByStudentIdOrderByCreatedAtDesc(student().id).get(0);
        Room room = target();
        long application = apply(student, room.id);
        assertEquals(oldRoom, student().roomId);
        mvc.perform(post("/api/room-applications").session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ApplicationRequest(room.id, "再次申请"))))
                .andExpect(status().isConflict());
        decision(admin, application, true);
        assertEquals(room.id, student().roomId);
        assertEquals(0, accounts.countByRoomId(oldRoom));
        assertEquals(1, accounts.countByRoomId(room.id));
        assertEquals(oldRoom, repairs.findById(oldRepair.id).orElseThrow().roomId);
        long newRepair = createRepair(student);
        assertEquals(room.id, repairs.findById(newRepair).orElseThrow().roomId);
        mvc.perform(get("/api/residence-history").session(student)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("MOVE"));
        mvc.perform(patch("/api/room-applications/{id}/decision", application).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\":true,\"note\":\"重复审批\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/me/room").session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("roomId", oldRoom)))).andExpect(status().isNotFound());
    }

    @Test
    void approvalRechecksBedsAndCannotOverfill() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        Long oldRoom = student().roomId;
        Room room = target();
        long application = apply(session, room.id);
        accounts.save(new Account("occupied", student().passwordHash, "其他住户", Role.STUDENT, room.id));
        mvc.perform(patch("/api/room-applications/{id}/decision", application).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\":true,\"note\":\"同意\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("该宿舍已满"));
        assertEquals(oldRoom, student().roomId);
        assertEquals(ApplicationStatus.PENDING, applications.findById(application).orElseThrow().status);
        mvc.perform(get("/api/me/available-rooms").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(not(hasItem(room.id.intValue()))));
        decision(admin, application, false);
        mvc.perform(post("/api/room-applications").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ApplicationRequest(room.id, "满员申请"))))
                .andExpect(status().isConflict());
    }

    @Test
    void withdrawalAndApplicationPrivacyAreEnforced() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        Room room = target();
        long application = apply(session, room.id);
        accounts.save(new Account("other", student().passwordHash, "其他学生", Role.STUDENT, null));
        MockHttpSession other = login("other", "Student123!");
        mvc.perform(get("/api/room-applications").session(other)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(patch("/api/room-applications/{id}/withdraw", application).session(other)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/room-applications/{id}/decision", application).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\":true,\"note\":\"自己审批\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/room-applications/{id}/withdraw", application).session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("WITHDRAWN"));
        apply(session, room.id);
    }

    @Test
    void firstResidenceAndInvalidApplicationsAreHandled() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        mvc.perform(post("/api/room-applications").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new ApplicationRequest(student().roomId, "当前宿舍")))).andExpect(status().isConflict());
        for (String body : new String[] {"{}", "{\"roomId\":0,\"reason\":\"测试\"}", "{\"roomId\":1,\"reason\":\" \"}"}) {
            mvc.perform(post("/api/room-applications").session(session).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/room-applications").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"roomId\":999999,\"reason\":\"不存在\"}")).andExpect(status().isNotFound());
        student().roomId = null;
        accounts.flush();
        long application = apply(session, target().id);
        decision(admin, application, true);
        assertEquals(ResidenceAction.INITIAL, residences.findByStudentIdOrderByCreatedAtDescIdDesc(student().id).get(0).action);
    }

    @Test
    void repairTimelineAndSingleOwnerReviewFormACompleteWorkflow() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        long repair = createRepair(session);
        mvc.perform(post("/api/repairs/{id}/review", repair).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5,\"comment\":\"提前评价\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/repairs/{id}/status", repair).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\",\"note\":\"跳过受理\"}")).andExpect(status().isConflict());
        mvc.perform(patch("/api/repairs/{id}/status", repair).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"PROCESSING\",\"note\":\"安排检查\"}")).andExpect(status().isOk());
        mvc.perform(patch("/api/repairs/{id}/status", repair).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\"}")).andExpect(status().isBadRequest());
        mvc.perform(patch("/api/repairs/{id}/status", repair).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"COMPLETED\",\"note\":\"更换水龙头并检查正常\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.completedAt").isNotEmpty());
        mvc.perform(post("/api/repairs/{id}/review", repair).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":6}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/repairs/{id}/review", repair).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5,\"comment\":\"已修好\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(5));
        mvc.perform(post("/api/repairs/{id}/review", repair).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":4}")).andExpect(status().isConflict());
        mvc.perform(get("/api/repairs/{id}", repair).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.events.length()").value(4)).andExpect(jsonPath("$.repair.category").value("WATER_ELECTRIC"));
        accounts.save(new Account("other", student().passwordHash, "其他学生", Role.STUDENT, null));
        MockHttpSession other = login("other", "Student123!");
        mvc.perform(get("/api/repairs/{id}", repair).session(other)).andExpect(status().isForbidden());
        mvc.perform(post("/api/repairs/{id}/review", repair).session(other).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rating\":5}")).andExpect(status().isForbidden());
    }

    @Test
    void messagesAreOwnedAndReadStatePersists() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        mvc.perform(post("/api/notices").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"停水通知\",\"content\":\"明日检修\"}")).andExpect(status().isOk());
        SiteMessage message = messages.findByRecipientIdOrderByCreatedAtDescIdDesc(student().id).get(0);
        mvc.perform(get("/api/messages").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].read").value(false));
        mvc.perform(patch("/api/messages/{id}/read", message.id).session(admin)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/messages/{id}/read", message.id).session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));
        createRepair(session);
        mvc.perform(patch("/api/messages/read-all").session(session)).andExpect(status().isOk());
        assertTrue(messages.findByRecipientIdOrderByCreatedAtDescIdDesc(student().id).stream().allMatch(m -> m.read));
        assertTrue(messages.findByRecipientIdOrderByCreatedAtDescIdDesc(accounts.findByUsername("admin").orElseThrow().id)
                .stream().anyMatch(m -> !m.read));
    }

    @Test
    void checkoutAndDeactivationPreserveHistoryAndReleaseBeds() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        Long oldRoom = student().roomId;
        long repairCount = repairs.count();
        mvc.perform(patch("/api/students/{id}/active", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isConflict());
        mvc.perform(post("/api/students/{id}/checkout", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"毕业退宿\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.roomId").isEmpty());
        assertEquals(0, accounts.countByRoomId(oldRoom));
        assertEquals(repairCount, repairs.count());
        mvc.perform(get("/api/residence-history").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("CHECKOUT"));
        mvc.perform(delete("/api/students/{id}", student().id).session(admin)).andExpect(status().isConflict());
        mvc.perform(patch("/api/students/{id}/active", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/me").session(session)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"2026001\",\"password\":\"Student123!\"}")).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/students/{id}/active", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":true}")).andExpect(status().isOk());
        login("2026001", "Student123!");
    }

    @Test
    void pendingApplicationBlocksConflictingAdminChanges() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        apply(session, target().id);
        mvc.perform(post("/api/students/{id}/checkout", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"退宿\"}")).andExpect(status().isConflict());
        mvc.perform(put("/api/students/{id}", student().id).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StudentRequest("2026001", "演示学生", "", null))))
                .andExpect(status().isConflict());
    }

    @Test
    void statisticsUseRealDataAndAreAdminOnly() throws Exception {
        MockHttpSession admin = login("admin", "Admin123!");
        MockHttpSession session = login("2026001", "Student123!");
        mvc.perform(get("/api/statistics").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/api/statistics").session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.buildings[0].beds").value(8))
                .andExpect(jsonPath("$.buildings[0].occupied").value(1))
                .andExpect(jsonPath("$.months.length()").value(6)).andExpect(jsonPath("$.timedRepairs").value(0));
    }

    @Test
    void anonymousAndStudentAdminBoundariesAreEnforced() throws Exception {
        for (String path : new String[] {"/messages", "/room-applications", "/residence-history", "/statistics"})
            mvc.perform(get("/api" + path)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/me/password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"oldpassword\",\"newPassword\":\"newpassword\",\"confirmPassword\":\"newpassword\"}"))
                .andExpect(status().isUnauthorized());
        MockHttpSession session = login("2026001", "Student123!");
        mvc.perform(post("/api/students/{id}/checkout", student().id).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"自己退宿\"}")).andExpect(status().isForbidden());
        mvc.perform(patch("/api/students/{id}/active", student().id).session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active\":false}")).andExpect(status().isForbidden());
    }
}
