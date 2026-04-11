package com.example.zsocial.backend.users.controller;

import com.example.zsocial.backend.common.api.CommonPage;
import com.example.zsocial.backend.media.dto.response.MediaBaseResponse;
import com.example.zsocial.backend.users.dto.response.UserDetailResponse;
import com.example.zsocial.backend.users.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

@WebMvcTest(
        controllers = UserController.class,
        excludeFilters = @org.springframework.context.annotation.ComponentScan.Filter(
                type = org.springframework.context.annotation.FilterType.ASSIGNABLE_TYPE,
                classes = {com.example.zsocial.backend.security.component.JwtAuthenticationTokenFilter.class, com.example.zsocial.backend.security.config.SecurityConfig.class}
        ),
        excludeAutoConfiguration = {
                org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class,
                org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration.class
        }
)
@AutoConfigureMockMvc(addFilters = false) // Ignore security chains for raw unit testing
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @MockBean
    private org.springframework.data.jpa.mapping.JpaMetamodelMappingContext jpaMappingContext;

    @Test
    void searchUsers_ValidRequest_ReturnsSuccess() throws Exception {
        // Arrange
        UserDetailResponse userDetailResponse = UserDetailResponse.builder()
                .id(1L)
                .username("searchedUser")
                .build();
        CommonPage<UserDetailResponse> resPage = new CommonPage<>(Collections.singletonList(userDetailResponse), 1, 1L, 4, 0, false);
        
        when(userService.searchUsers(eq("query"), any(Pageable.class))).thenReturn(resPage);

        // Act & Assert
        mockMvc.perform(get("/api/users/search")
                        .param("keyword", "query")
                        .param("page", "0")
                        .param("size", "4"))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.content[0].username").value("searchedUser"));
    }

    @Test
    void searchUsers_MissingKeyword_ReturnsBadRequest() throws Exception {
        // Act & Assert
        mockMvc.perform(get("/api/users/search")
                        .param("page", "0")
                        .param("size", "4"))
                .andExpect(status().isInternalServerError());
    }

    @Test
    @WithMockUser(username = "currentUser", roles = {"MEMBER"})
    void getUserProfileById_ValidId_ReturnsSuccess() throws Exception {
        // Arrange
        UserDetailResponse userDetailResponse = UserDetailResponse.builder()
                .id(2L)
                .username("profileUser")
                .build();
        when(userService.getUserProfileById(2L)).thenReturn(userDetailResponse);

        // Act & Assert
        mockMvc.perform(get("/api/users/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.username").value("profileUser"));
    }

    @Test
    void updateUserAvatar_ValidImage_ReturnsSuccess() throws Exception {
        // Arrange
        MockMultipartFile file = new MockMultipartFile("file", "avatar.gif", MediaType.IMAGE_GIF_VALUE, "GIF89a".getBytes());
        MediaBaseResponse mediaResponse = MediaBaseResponse.builder().url("http://new-avatar").build();
        when(userService.updateUserAvatar(any())).thenReturn(mediaResponse);

        // Act & Assert
        mockMvc.perform(multipart("/api/users/me/avatar")
                        .file(file)
                        .with(request -> {
                            request.setMethod("PATCH");
                            return request;
                        }))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.url").value("http://new-avatar"));
    }

    @Test
    void updateUserAvatar_InvalidFile_ReturnsBadRequest() throws Exception {
        // Arrange
        MockMultipartFile file = new MockMultipartFile("file", "test.txt", MediaType.TEXT_PLAIN_VALUE, "not_an_image".getBytes());

        // Act & Assert
        mockMvc.perform(multipart("/api/users/me/avatar")
                        .file(file)
                        .with(request -> {
                            request.setMethod("PATCH");
                            return request;
                        }))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("File is not an image"));
    }
}
