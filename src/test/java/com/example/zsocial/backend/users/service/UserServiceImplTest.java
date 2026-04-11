package com.example.zsocial.backend.users.service;

import com.example.zsocial.backend.common.exception.ApiException;
import com.example.zsocial.backend.media.repository.MediaRepository;
import com.example.zsocial.backend.media.service.MediaService;
import com.example.zsocial.backend.security.util.JwtUtil;
import com.example.zsocial.backend.social.service.FollowService;
import com.example.zsocial.backend.users.dto.request.UserRegisterRequest;
import com.example.zsocial.backend.users.dto.response.UserLoginResponse;
import com.example.zsocial.backend.users.factory.UserFactory;
import com.example.zsocial.backend.users.mapper.UserMapper;
import com.example.zsocial.backend.users.model.User;
import com.example.zsocial.backend.users.model.enums.RoleType;
import com.example.zsocial.backend.users.model.enums.UserStatus;
import com.example.zsocial.backend.users.repository.UserRepository;
import com.example.zsocial.backend.users.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock private TransactionTemplate transactionTemplate;
    @Mock private MediaService mediaService;
    @Mock private FollowService followService;
    @Mock private UserRepository userRepository;
    @Mock private MediaRepository mediaRepository;
    @Mock private UserMapper userMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtUtil jwtUtil;
    @Mock private UserFactory userFactory;

    @InjectMocks
    private UserServiceImpl userService;

    private User buildValidUser() {
        return User.builder()
                .id(1L)
                .username("testuser")
                .password("encoded_pass")
                .role(RoleType.GUEST)
                .status(UserStatus.ACTIVE)
                .build();
    }

    private UserRegisterRequest buildRegisterReq(RoleType role) {
        UserRegisterRequest req = new UserRegisterRequest();
        req.setUsername("newuser");
        req.setPassword("pass");
        req.setRole(role);
        return req;
    }

    @Test
    void register_AdminRole_ThrowsApiException() {
        // Arrange
        UserRegisterRequest req = buildRegisterReq(RoleType.ADMIN);

        // Act & Assert
        assertThatThrownBy(() -> userService.register(req))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Admin registration is not allowed");
    }

    @Test
    void register_UsernameExists_ThrowsApiException() {
        // Arrange
        UserRegisterRequest req = buildRegisterReq(RoleType.GUEST);
        when(userRepository.findByUsername(req.getUsername())).thenReturn(Optional.of(buildValidUser()));

        // Act & Assert
        assertThatThrownBy(() -> userService.register(req))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Username already exists");
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_Success_ReturnsUser() {
        // Arrange
        UserRegisterRequest req = buildRegisterReq(RoleType.GUEST);
        User mockUser = buildValidUser();
        
        when(userRepository.findByUsername(req.getUsername())).thenReturn(Optional.empty());
        when(userFactory.create(req)).thenReturn(mockUser);
        when(passwordEncoder.encode(req.getPassword())).thenReturn("encoded_pass");
        when(userRepository.save(mockUser)).thenReturn(mockUser);

        // Act
        User res = userService.register(req);

        // Assert
        assertThat(res).isNotNull();
        assertThat(res.getPassword()).isEqualTo("encoded_pass");
        verify(passwordEncoder).encode("pass");
        verify(userRepository).save(mockUser);
    }

    @Test
    void login_AuthenticationFails_ThrowsException() {
        // Arrange
        String username = "testuser";
        String password = "wrongpassword";
        when(authenticationManager.authenticate(any())).thenThrow(new AuthenticationException("Bad credentials") {});

        // Act & Assert
        assertThatThrownBy(() -> userService.login(username, password))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Bad credentials");
    }

    @Test
    void login_UserNotActive_ThrowsException() {
        // Arrange
        String username = "testuser";
        String password = "password";
        User inactiveUser = buildValidUser();
        inactiveUser.setStatus(UserStatus.BANNED);

        when(authenticationManager.authenticate(any())).thenReturn(null);
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(inactiveUser));

        // Act & Assert
        assertThatThrownBy(() -> userService.login(username, password))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("User is not active");
    }

    @Test
    void login_Success_ReturnsLoginResponse() {
        // Arrange
        String username = "testuser";
        String password = "password";
        User activeUser = buildValidUser();
        activeUser.setFullName("Test User");
        
        when(authenticationManager.authenticate(any())).thenReturn(null);
        when(userRepository.findByUsername(username)).thenReturn(Optional.of(activeUser));
        when(jwtUtil.generateToken(activeUser.getUsername(), activeUser.getRole().name(), activeUser.getId()))
                .thenReturn("mock_token");

        // Act
        UserLoginResponse res = userService.login(username, password);

        // Assert
        assertThat(res).isNotNull();
        assertThat(res.getToken()).isEqualTo("mock_token");
        assertThat(res.getUserId()).isEqualTo(activeUser.getId());
        assertThat(res.getFullName()).isEqualTo("Test User");
        assertThat(res.getRole()).isEqualTo(RoleType.GUEST);
    }

    @Test
    void loadUserByUsername_NotFound_ThrowsException() {
        // Arrange
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> userService.loadUserByUsername("unknown"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("User not found");
    }

    @Test
    void loadUserByUsername_Success_ReturnsUser() {
        // Arrange
        User user = buildValidUser();
        when(userRepository.findByUsername("testuser")).thenReturn(Optional.of(user));

        // Act
        User res = userService.loadUserByUsername("testuser");

        // Assert
        assertThat(res).isNotNull();
        assertThat(res.getUsername()).isEqualTo("testuser");
    }

    @Test
    void getUserById_NotFound_ThrowsException() {
        // Arrange
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        // Act & Assert
        assertThatThrownBy(() -> userService.getUserById(99L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("User not found with id: 99");
    }

    @Test
    void getUserById_Success_ReturnsUser() {
        // Arrange
        User user = buildValidUser();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        // Act
        User res = userService.getUserById(1L);

        // Assert
        assertThat(res).isNotNull();
        assertThat(res.getId()).isEqualTo(1L);
    }

}
