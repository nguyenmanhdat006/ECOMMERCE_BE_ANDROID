package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.entities.User;
import com.nguyendat.shopee_be.repositories.UserDetailRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.nguyendat.shopee_be.controllers.UserDetailController;
import com.nguyendat.shopee_be.exceptions.GlobalExceptionHandler;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UserProfileTest {
    private final UserDetailRepository users = mock(UserDetailRepository.class);
    private final User user = User.builder().email("me@example.test").enabled(true).build();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        UserService service = new UserService();
        ReflectionTestUtils.setField(service, "userDetailRepository", users);
        UserDetailController controller = new UserDetailController();
        ReflectionTestUtils.setField(controller, "userService", service);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(users.findByEmail(user.getEmail())).thenReturn(user);
        when(users.save(user)).thenReturn(user);
    }

    @Test
    void onlyUpdatesSignedInUsersContactFields() throws Exception {
        mvc.perform(put("/api/user/profile").principal(user::getEmail).contentType("application/json")
                .content("""
                        {"lastName":" Nguyễn ","firstName":" Lan ","phoneNumber":"0912 345 678",
                         "email":"other@example.test","role":"ADMIN","enabled":false,"id":"other"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Lan"))
                .andExpect(jsonPath("$.lastName").value("Nguyễn"))
                .andExpect(jsonPath("$.phoneNumber").value("0912345678"))
                .andExpect(jsonPath("$.email").value("me@example.test"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.enabled").value(true));
        verify(users).save(user);
    }

    @Test
    void invalidFieldsDoNotChangeUser() throws Exception {
        for (String body : new String[]{
                """
                {"firstName":" ", "lastName":"", "phoneNumber":""}
                """,
                """
                {"firstName":"Lan","lastName":"B","phoneNumber":"abc"}
                """,
                """
                {"role":"ADMIN"}
                """}) {
            mvc.perform(put("/api/user/profile").principal(user::getEmail)
                    .contentType("application/json").content(body)).andExpect(status().isBadRequest());
        }
        verify(users, never()).save(any());
    }

    @Test
    void canClearOptionalPhone() throws Exception {
        user.setPhoneNumber("0912345678");
        mvc.perform(put("/api/user/profile").principal(user::getEmail).contentType("application/json")
                .content("""
                         {"firstName":"Lan","lastName":"","phoneNumber":""}
                         """)).andExpect(status().isOk());
        assertNull(user.getPhoneNumber());
        verify(users).save(user);
    }
}
