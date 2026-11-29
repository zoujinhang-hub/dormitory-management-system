package edu.practice.housing;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProfileTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccountRepository accounts;

    private MockHttpSession login(String username, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new LoginRequest(username, password))))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }

    @ParameterizedTest
    @CsvSource({ "admin, Admin123!", "2026001, Student123!" })
    void userCanSaveNicknameWithoutChangingAccountDetails(String username, String password) throws Exception {
        MockHttpSession session = login(username, password);
        Account account = accounts.findByUsername(username).orElseThrow();
        String originalName = account.displayName;
        String originalPassword = account.passwordHash;
        Role originalRole = account.role;
        Long originalRoom = account.roomId;

        mvc.perform(patch("/api/me").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"  新的昵称  \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("新的昵称"))
                .andExpect(jsonPath("$.username").value(username))
                .andExpect(jsonPath("$.displayName").value(originalName))
                .andExpect(jsonPath("$.role").value(originalRole.name()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        accounts.flush();
        mvc.perform(get("/api/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("新的昵称"));

        mvc.perform(post("/api/logout").session(session)).andExpect(status().isOk());
        MockHttpSession newSession = login(username, password);
        mvc.perform(get("/api/me").session(newSession)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("新的昵称"));
        Account saved = accounts.findByUsername(username).orElseThrow();
        assertEquals(originalName, saved.displayName);
        assertEquals(originalPassword, saved.passwordHash);
        assertEquals(originalRole, saved.role);
        assertEquals(originalRoom, saved.roomId);
    }

    @Test
    void anonymousUserCannotUpdateProfile() throws Exception {
        mvc.perform(patch("/api/me").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nickname\":\"未登录昵称\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nicknameValidationRejectsInvalidValuesAndAcceptsLengthLimit() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        String originalNickname = accounts.findByUsername("2026001").orElseThrow().nickname;
        for (String body : new String[] { "{}", "{\"nickname\":null}", "{\"nickname\":\"\"}",
                "{\"nickname\":\"   \"}", json.writeValueAsString(Map.of("nickname", "a".repeat(41))) }) {
            mvc.perform(patch("/api/me").session(session).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        assertEquals(originalNickname, accounts.findByUsername("2026001").orElseThrow().nickname);
        String longestNickname = "好".repeat(40);
        mvc.perform(patch("/api/me").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("nickname", longestNickname))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value(longestNickname));
    }

    @Test
    void profileUpdateCannotTargetAnotherUserOrChangePrivileges() throws Exception {
        MockHttpSession session = login("2026001", "Student123!");
        Account admin = accounts.findByUsername("admin").orElseThrow();
        String adminNickname = admin.nickname;
        Account student = accounts.findByUsername("2026001").orElseThrow();
        String studentName = student.displayName;
        Long studentRoom = student.roomId;

        mvc.perform(patch("/api/me").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("nickname", "学生昵称", "id", admin.id,
                        "username", "admin", "role", "ADMIN", "roomId", 999L, "displayName", "其他姓名"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(student.id))
                .andExpect(jsonPath("$.username").value("2026001"))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.displayName").value(studentName))
                .andExpect(jsonPath("$.nickname").value("学生昵称"));

        assertEquals(adminNickname, accounts.findByUsername("admin").orElseThrow().nickname);
        assertEquals(studentRoom, accounts.findByUsername("2026001").orElseThrow().roomId);
    }
}
