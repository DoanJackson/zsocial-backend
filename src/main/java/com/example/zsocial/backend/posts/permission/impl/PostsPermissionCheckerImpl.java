package com.example.zsocial.backend.posts.permission.impl;

import com.example.zsocial.backend.common.api.ResultCode;
import com.example.zsocial.backend.common.exception.ApiException;
import com.example.zsocial.backend.posts.model.Posts;
import com.example.zsocial.backend.posts.model.enums.PostStatus;
import com.example.zsocial.backend.posts.permission.PostsPermissionChecker;
import com.example.zsocial.backend.posts.repository.PostsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Objects;

import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PostsPermissionCheckerImpl implements PostsPermissionChecker {

    private final PostsRepository postsRepository;

    @Override
    public boolean canUserInteractPost(Long userId, Long postId) {
        Posts post = postsRepository.findById(postId)
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Post not found"));
        return canUserInteractPost(userId, post);
    }

    @Override
    public boolean canUserInteractPost(Long userId, Posts post) {
        PostStatus status = post.getStatus();
        if (status == PostStatus.BANNED) {
            return false;
        }
        boolean isOwner = Objects.equals(post.getUser().getId(), userId);
        if (isOwner) return true;
        return status == PostStatus.PUBLIC;
    }

}
