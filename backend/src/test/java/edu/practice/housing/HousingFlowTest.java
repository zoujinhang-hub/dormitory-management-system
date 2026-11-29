package edu.practice.housing;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HousingFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;
    @Autowired RepairRepository repairs;

    private MockHttpSession login(String username, String password) throws Exception {
        HttpSession session = mvc.perform(post("/api/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
        return (MockHttpSession) session;
    }

    private long createRoom(MockHttpSession admin, int capacity) throws Exception {
        String response = mvc.perform(post("/api/rooms").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new RoomRequest("测试楼", "901", capacity))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("id").asLong();
    }

    private long createStudent(MockHttpSession admin, String username, Long roomId) throws Exception {
        String response = mvc.perform(post("/api/students").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StudentRequest(username, "测试学生", "Student123!", roomId))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("id").asLong();
    }

    private long createRepair(MockHttpSession student, String description) throws Exception {
        String response = mvc.perform(post("/api/repairs").session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new RepairRequest(description))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).path("id").asLong();
    }

    @Test
    void studentRepairAndAdminWorkflow() throws Exception {
        MockHttpSession student = login("2026001", "Student123!");
        mvc.perform(get("/api/students").session(student)).andExpect(status().isForbidden());
        mvc.perform(post("/api/repairs").session(student).contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\":\"水龙头漏水\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"));
        mvc.perform(get("/api/repairs").session(student)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].description").value("水龙头漏水"));

        MockHttpSession admin = login("admin", "Admin123!");
        mvc.perform(get("/api/students").session(admin)).andExpect(status().isOk());
        mvc.perform(post("/api/rooms").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"building\":\"东区 2 栋\",\"number\":\"201\",\"capacity\":4}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.number").value("201"));
    }

    @Test
    void anonymousRequestNeedsLogin() throws Exception {
        mvc.perform(get("/api/notices")).andExpect(status().isUnauthorized());
    }

    @Test
    void fullRoomRejectsNewStudent() throws Exception {
        MockHttpSession admin = login("admin", "Admin123!");
        long roomId = createRoom(admin, 1);
        createStudent(admin, "capacity-resident", roomId);

        mvc.perform(post("/api/students").session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StudentRequest("capacity-rejected", "满员测试", "Student123!", roomId))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("该宿舍已满"));

        assertEquals(1, accounts.countByRoomId(roomId));
        assertTrue(accounts.findByUsername("capacity-rejected").isEmpty());
    }

    @Test
    void fullRoomRejectsStudentMove() throws Exception {
        MockHttpSession admin = login("admin", "Admin123!");
        long roomId = createRoom(admin, 1);
        createStudent(admin, "capacity-resident", roomId);
        long studentId = createStudent(admin, "capacity-moving", null);

        mvc.perform(put("/api/students/{id}", studentId).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StudentRequest("capacity-moving", "调宿测试", "", roomId))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("该宿舍已满"));

        assertEquals(1, accounts.countByRoomId(roomId));
        assertNull(accounts.findById(studentId).orElseThrow().roomId);
    }

    @Test
    void fullRoomAllowsEditingCurrentResident() throws Exception {
        MockHttpSession admin = login("admin", "Admin123!");
        long roomId = createRoom(admin, 1);
        long studentId = createStudent(admin, "capacity-resident", roomId);

        mvc.perform(put("/api/students/{id}", studentId).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StudentRequest("capacity-resident", "修改后的姓名", "", roomId))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("修改后的姓名"));

        assertEquals(1, accounts.countByRoomId(roomId));
    }

    @Test
    void studentCannotUseAdminActions() throws Exception {
        MockHttpSession student = login("2026001", "Student123!");
        long repairId = createRepair(student, "权限测试报修");

        mvc.perform(get("/api/students").session(student)).andExpect(status().isForbidden());
        mvc.perform(get("/api/summary").session(student)).andExpect(status().isForbidden());
        mvc.perform(post("/api/rooms").session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new RoomRequest("测试楼", "901", 4))))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/notices").session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new NoticeRequest("越权公告", "学生不能发布公告"))))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/repairs/{id}/status", repairId).session(student).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StatusRequest(RepairStatus.COMPLETED, "维修完成"))))
                .andExpect(status().isForbidden());

        assertEquals(RepairStatus.SUBMITTED, repairs.findById(repairId).orElseThrow().status);
    }

    @Test
    void studentOnlySeesOwnRoomAndRepairs() throws Exception {
        MockHttpSession admin = login("admin", "Admin123!");
        long otherRoomId = createRoom(admin, 4);
        long otherStudentId = createStudent(admin, "2026999", otherRoomId);
        MockHttpSession student = login("2026001", "Student123!");
        MockHttpSession otherStudent = login("2026999", "Student123!");
        Account account = accounts.findByUsername("2026001").orElseThrow();
        long ownRepairId = createRepair(student, "自己的报修");
        long otherRepairId = createRepair(otherStudent, "其他学生的报修");

        mvc.perform(get("/api/rooms").session(student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(account.roomId));
        mvc.perform(get("/api/repairs").session(student)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].studentId").value(everyItem(is(account.id.intValue()))));
        mvc.perform(get("/api/rooms").session(otherStudent)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(otherRoomId));
        mvc.perform(get("/api/repairs").session(otherStudent)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].studentId").value(otherStudentId));
        mvc.perform(get("/api/repairs").session(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(hasItems((int) ownRepairId, (int) otherRepairId)));
    }

    @Test
    void repairStatusCannotMoveBackwards() throws Exception {
        MockHttpSession student = login("2026001", "Student123!");
        MockHttpSession admin = login("admin", "Admin123!");
        long repairId = createRepair(student, "状态流转测试");

        mvc.perform(patch("/api/repairs/{id}/status", repairId).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StatusRequest(RepairStatus.PROCESSING))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PROCESSING"));
        mvc.perform(patch("/api/repairs/{id}/status", repairId).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StatusRequest(RepairStatus.SUBMITTED))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("报修状态不能回退"));
        assertEquals(RepairStatus.PROCESSING, repairs.findById(repairId).orElseThrow().status);

        mvc.perform(patch("/api/repairs/{id}/status", repairId).session(admin).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new StatusRequest(RepairStatus.COMPLETED, "维修完成"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        for (RepairStatus previous : new RepairStatus[] { RepairStatus.PROCESSING, RepairStatus.SUBMITTED }) {
            mvc.perform(patch("/api/repairs/{id}/status", repairId).session(admin).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(new StatusRequest(previous))))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("报修状态不能回退"));
            assertEquals(RepairStatus.COMPLETED, repairs.findById(repairId).orElseThrow().status);
        }
    }
}
