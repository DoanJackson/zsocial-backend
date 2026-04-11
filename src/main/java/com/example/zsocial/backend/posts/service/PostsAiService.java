package com.example.zsocial.backend.posts.service;

import com.example.zsocial.backend.posts.dto.request.PostsSearchRequest;
import com.example.zsocial.backend.posts.dto.response.PostsCreatedPayload;

import java.util.List;

import org.springframework.data.domain.Pageable;

public interface PostsAiService {
    public void saveOrUpdatePostVector(PostsCreatedPayload payload);

    public List<Long> searchSimilarPosts(String query, int topK);

    public List<Long> searchWithPagination(PostsSearchRequest request, Pageable pageable);

    public void deletePostVector(Long postId);
}
