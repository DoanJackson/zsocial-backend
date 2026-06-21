package com.example.zsocial.backend.posts.repository;

import com.example.zsocial.backend.posts.model.Posts;
import com.example.zsocial.backend.posts.model.enums.PostStatus;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PostsRepository extends JpaRepository<Posts, Long>, JpaSpecificationExecutor<Posts> {

    Optional<Posts> findByIdAndUserId(Long postId, Long userId);

    @Query("SELECT p FROM Posts p WHERE (p.user.id = :id OR p.user.id in (SELECT f.following.id FROM Follow f WHERE f.follower.id = :id)) AND p.status = 'PUBLIC' ORDER BY p.id DESC ")
    Slice<Posts> findFriendPostsFirstPage(@Param("id") Long userId, Pageable pageable);

    @Query("SELECT p FROM Posts p WHERE (p.user.id = :id OR p.user.id in (SELECT f.following.id FROM Follow f WHERE f.follower.id = :id)) AND p.id < :lastPostId  AND p.status = 'PUBLIC' ORDER BY p.id DESC ")
    Slice<Posts> findFriendPostsNextPage(@Param("id") Long userId, @Param("lastPostId") Long lastPostId, Pageable pageable);

    @Query("SELECT p FROM Posts p " +
            "WHERE p.user.id <> :id " +
            "AND p.user.id NOT IN (SELECT f.following.id FROM Follow f WHERE f.follower.id = :id) " +
            "AND p.status = 'PUBLIC' " +
            "ORDER BY p.id DESC ")
    Slice<Posts> findSuggestPostsFirstPage(@Param("id") Long userId, Pageable pageable);

    @Query("SELECT p FROM Posts p " +
            "WHERE p.user.id <> :id " +
            "AND p.user.id NOT IN (SELECT f.following.id FROM Follow f WHERE f.follower.id = :id) " +
            "AND p.status = 'PUBLIC' " +
            "AND p.id < :lastPostId " +
            "ORDER BY p.id DESC ")
    Slice<Posts> findSuggestedPostsNextPage(@Param("id") Long userId, @Param("lastPostId") Long lastPostId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM posts WHERE id = :postId", nativeQuery = true)
    void deletePostById(Long postId);

    boolean existsByIdAndUserId(Long postId, Long userId);

    boolean existsByIdAndStatus(Long postId, PostStatus status);

}
