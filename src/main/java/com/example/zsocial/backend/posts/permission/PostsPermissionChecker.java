package com.example.zsocial.backend.posts.permission;

import com.example.zsocial.backend.posts.model.Posts;

public interface PostsPermissionChecker {
    boolean canUserInteractPost(Long userId, Long postId);

    boolean canUserInteractPost(Long userId, Posts post);
}
