package com.example.zsocial.backend.posts.dto.response;

import java.time.LocalDateTime;

import com.example.zsocial.backend.posts.model.enums.PostStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;

@Data
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public class PostsCreatedPayload {
    private Long postId;
    private String title;
    private String content;
    private PostStatus status;
    private LocalDateTime createdAt;
}
