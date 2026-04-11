package com.example.zsocial.backend.posts.event;

import com.example.zsocial.backend.posts.dto.response.PostsCreatedPayload;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class PostsCreatedEvent {
    private PostsCreatedPayload payload;
}
