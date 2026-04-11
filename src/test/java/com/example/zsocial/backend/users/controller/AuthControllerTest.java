package com.example.zsocial.backend.users.controller;

import com.example.zsocial.backend.infrastructure.captcha.CaptchaService;
import com.example.zsocial.backend.users.dto.request.UserLoginRequest;
import com.example.zsocial.backend.users.dto.request.UserRegisterRequest;
import com.example.zsocial.backend.users.dto.response.UserLoginResponse;
import com.example.zsocial.backend.users.model.enums.RoleType;
import com.example.zsocial.backend.users.service.OAuth2Service;
import com.example.zsocial.backend.users.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AuthController.class,
        excludeFilters = @org.springframework.context.annotation.ComponentScan.Filter(
                type = org.springframework.context.annotation.FilterType.ASSIGNABLE_TYPE,
                classes = {com.example.zsocial.backend.security.component.JwtAuthenticationTokenFilter.class, com.example.zsocial.backend.security.config.SecurityConfig.class}
        ),
        excludeAutoConfiguration = {
                org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
                org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
        }
)
@AutoConfigureMockMvc(addFilters = false) // Disable security filters for unit testing
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private UserService userService;

    @MockBean
    private OAuth2Service oAuth2Service;

    @MockBean
    private CaptchaService captchaService;

    @MockBean
    private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

    @Test
    void register_ValidRequest_ReturnsSuccess() throws Exception {
        // Arrange
        UserRegisterRequest req = new UserRegisterRequest();
        req.setUsername("testuser");
        req.setPassword("password");
        req.setRole(RoleType.GUEST);

        when(userService.register(any(UserRegisterRequest.class))).thenReturn(null);

        // Act & Assert
        mockMvc.perform(post("/api/sso/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("User registered successfully"));
    }

    @Test
    void register_InvalidRequest_ReturnsBadRequest() throws Exception {
        // Arrange
        UserRegisterRequest req = new UserRegisterRequest();
        // Missing username/password

        // Act & Assert
        mockMvc.perform(post("/api/sso/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_ValidRequest_ReturnsSuccess() throws Exception {
        // Arrange
        UserLoginRequest req = new UserLoginRequest();
        req.setUsername("testuser");
        req.setPassword("password");

        UserLoginResponse res = UserLoginResponse.builder()
                .token("mock_token")
                .userId(1L)
                .build();

        when(userService.login("testuser", "password")).thenReturn(res);

        // Act & Assert
        mockMvc.perform(post("/api/sso/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value("mock_token"));
    }

    @Test
    void login_InvalidRequest_ReturnsBadRequest() throws Exception {
        // Arrange
        UserLoginRequest req = new UserLoginRequest();
        // Missing fields

        // Act & Assert
        mockMvc.perform(post("/api/sso/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void googleLogin_ValidRequest_ReturnsSuccess() throws Exception {
        // Arrange
        Map<String, String> req = Map.of("code", "auth_code");
        UserLoginResponse res = UserLoginResponse.builder()
                .token("google_mock_token")
                .userId(2L)
                .build();

        when(oAuth2Service.authenticateGoogle("auth_code")).thenReturn(res);

        // Act & Assert
        mockMvc.perform(post("/api/sso/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.token").value("google_mock_token"));
    }
}
