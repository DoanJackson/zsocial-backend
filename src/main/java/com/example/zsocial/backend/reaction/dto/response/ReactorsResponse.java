package com.example.zsocial.backend.reaction.dto.response;

import java.time.LocalDateTime;

import com.example.zsocial.backend.users.dto.response.UserSummaryResponse;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class ReactorsResponse {
    private UserSummaryResponse user;
    private boolean isFollowedByMe;
    private LocalDateTime createdAt;
}
