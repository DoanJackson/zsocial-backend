package com.example.zsocial.backend.comment.service.impl;

import com.example.zsocial.backend.comment.dto.request.CommentCreateRequest;
import com.example.zsocial.backend.comment.dto.request.CommentUpdateRequest;
import com.example.zsocial.backend.comment.dto.response.CommentBaseResponse;
import com.example.zsocial.backend.comment.mapper.CommentMapper;
import com.example.zsocial.backend.comment.model.Comment;
import com.example.zsocial.backend.comment.permission.CommentPermissionChecker;
import com.example.zsocial.backend.comment.repository.CommentRepository;
import com.example.zsocial.backend.comment.service.CommentService;
import com.example.zsocial.backend.common.api.CommonPage;
import com.example.zsocial.backend.common.api.ResultCode;
import com.example.zsocial.backend.common.exception.ApiException;
import com.example.zsocial.backend.common.exception.Asserts;
import com.example.zsocial.backend.common.utils.SecurityUtils;
import com.example.zsocial.backend.infrastructure.filestorage.dto.UploadFileResult;
import com.example.zsocial.backend.media.dto.enums.MediaTarget;
import com.example.zsocial.backend.media.mapper.MediaMapper;
import com.example.zsocial.backend.media.model.Media;
import com.example.zsocial.backend.media.repository.MediaRepository;
import com.example.zsocial.backend.media.service.MediaService;
import com.example.zsocial.backend.posts.model.Posts;
import com.example.zsocial.backend.posts.model.enums.PostStatus;
import com.example.zsocial.backend.posts.permission.PostsPermissionChecker;
import com.example.zsocial.backend.posts.repository.PostsRepository;
import com.example.zsocial.backend.posts.service.PostsService;
import com.example.zsocial.backend.reaction.model.enums.ReactionTargetType;
import com.example.zsocial.backend.reaction.service.ReactionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommentServiceimpl implements CommentService {

    private final TransactionTemplate transactionTemplate;

    private final PostsPermissionChecker postsPermissionChecker;
    private final CommentPermissionChecker commentPermissionChecker;

    private final MediaService mediaService;
    private final ReactionService reactionService;

    private final CommentRepository commentRepository;
    private final MediaRepository mediaRepository;
    private final PostsRepository postsRepository;

    private final CommentMapper commentMapper;

    @Override
    public void createComment(Long postId, CommentCreateRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
//        tim bai post bang postId
        Posts post = postsRepository.findById(postId).orElseThrow(() -> new RuntimeException("Post not found"));
        if (post == null || !postsPermissionChecker.canUserInteractPost(userId, postId)) {
            Asserts.fail(ResultCode.FORBIDDEN, "User not allowed to comment on this post");
        }
        Comment parentComment = getParentComment(request.getParentId());
        List<UploadFileResult> uploadedFiles = uploadFile(post.getFolderId().toString(), userId.toString(), request.getFiles());
        try {
            transactionTemplate.execute(status -> {
                Comment comment = commentMapper.toComment(request, postId, userId);
                comment.setLevel(getCommentLevel(parentComment));
                comment.setParentComment(parentComment);
                Comment savedComment = commentRepository.save(comment);
                mediaService.attachMediasToEntity(uploadedFiles, MediaTarget.COMMENT, savedComment.getId());
                return savedComment;
            });
        } catch (Exception e) {
            List<String> fileNames = uploadedFiles.stream().map(UploadFileResult::getCloudName).toList();
            mediaService.cleanupFilesAsync(fileNames);
            if (e.getCause() instanceof ApiException) {
                throw (ApiException) e.getCause();
            }
            Asserts.fail(ResultCode.INTERNAL_SERVER_ERROR, "Failed to save media info to database: " + e.getMessage());
        }
    }

    @Override
    public void updateComment(Long commentId, CommentUpdateRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        Comment comment = commentRepository.findByIdAndUserId(commentId, userId)
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Comment not found"));
        List<UploadFileResult> uploadedFiles = uploadFile(comment.getPost().getFolderId().toString(), userId.toString(), request.getNewFiles());
//        Luu thong tin cac file can xoa sau khi cap nhat thanh cong
        List<String> filesToDelete = new ArrayList<>();
        try {
//            cap nhat thong tin comment va media trong db
            transactionTemplate.execute(status -> {
                commentMapper.updateCommentFromRequest(request, comment);
                filesToDelete.addAll(mediaService.processMediaUpdate(comment.getMedias(), request.getKeptMediaIds(), uploadedFiles));
                commentRepository.save(comment);
                return null;
            });
        } catch (Exception e) {
            List<String> fileNames = uploadedFiles.stream().map(UploadFileResult::getCloudName).collect(Collectors.toList());
            mediaService.cleanupFilesAsync(fileNames);
            if (e.getCause() instanceof ApiException) {
                throw (ApiException) e.getCause();
            }
            throw new ApiException(ResultCode.INTERNAL_SERVER_ERROR, "Failed to save media info to database: " + e.getMessage());
        }
//        xoa cac file bi xoa
        mediaService.cleanupFilesAsync(filesToDelete);
    }

    @Override
    public void deleteComment(Long commentId) {
        Comment comment = commentRepository.findByIdWithPost(commentId)
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Comment not found"));
        Long userId = SecurityUtils.getCurrentUserId();
        if (!commentPermissionChecker.canDeleteComment(userId, comment)) {
            Asserts.fail(ResultCode.FORBIDDEN, "User not allowed to delete this comment");
        }
        boolean hasChildren = commentRepository.existsByParentCommentId(comment.getId());
        if (hasChildren) {
            softDeleteComment(comment);
        } else {
            hardDeleteComment(comment);
        }
    }

    @Override
    public CommonPage<CommentBaseResponse> getCommentsByPostId(Long postId, Pageable pageable) {
//        List<Specification<Comment>> specs = new ArrayList<>();
//        specs.add(CommentSpecification.filterByPostId(postId));
        Page<Comment> comments = commentRepository.findAllByPostIdAndLevel(postId, 0, pageable);
        return getCommentPageResponse(comments, pageable);
    }

    @Override
    public CommonPage<CommentBaseResponse> getRepliesByCommentId(Long commentId, Pageable pageable) {
        Page<Comment> replies = commentRepository.findAllByParentCommentId(commentId, pageable);
        return getCommentPageResponse(replies, pageable);
    }

    private Comment getParentComment(Long parentId) {
        if (parentId == null) {
            return null;
        }
        Comment parentComment = commentRepository.findById(parentId)
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Parent comment not found"));
        if (parentComment.getLevel() != 2) {
            return parentComment;
        }
//        co the toi uu neu fe chuan va query chuan
        Comment parentResult = parentComment.getParentComment();
        if (parentResult == null) {
            Asserts.fail(ResultCode.INTERNAL_SERVER_ERROR, "Parent comment has been deleted");
            return null;
        }
        return parentResult;
    }

    private Integer getCommentLevel(Comment parentComment) {
        if (parentComment == null) {
            return 0;
        }
        return parentComment.getLevel() == 2 ? 2 : parentComment.getLevel() + 1;
    }

    private List<UploadFileResult> uploadFile(String folder_id, String user_id, List<MultipartFile> files) {
        String path = "posts/" + folder_id + "/" + user_id + "/";
        return mediaService.uploadFilesParallel(files, path);
    }

    private void softDeleteComment(Comment comment) {
        comment.setDeletedAt(LocalDateTime.now());
        comment.setContent("[deleted]");
        commentRepository.save(comment);
    }

    private void hardDeleteComment(Comment comment) {
        List<Media> mediaList = new ArrayList<>(comment.getMedias());
        List<String> fileNamesToDelete = mediaList.stream().map(Media::getCloudName).toList();
        transactionTemplate.execute(status -> {
            commentRepository.delete(comment);
            mediaRepository.deleteAll(mediaList);
            return null;
        });
        mediaService.cleanupFilesAsync(fileNamesToDelete);
    }

    private CommonPage<CommentBaseResponse> getCommentPageResponse(Page<Comment> commentsPage, Pageable pageable) {
        List<CommentBaseResponse> responses = processCommentPage(commentsPage.getContent());
        return new CommonPage<>(responses, commentsPage.getTotalPages(), commentsPage.getTotalElements(), pageable.getPageSize(), commentsPage.getNumber(), commentsPage.isEmpty());
    }

    private List<CommentBaseResponse> processCommentPage(List<Comment> comments) {
        if (comments.isEmpty()) return List.of();

        List<Long> parentIds = comments.stream().map(Comment::getId).toList();
        Long userId = SecurityUtils.getCurrentUserId();
        
        CompletableFuture<Map<Long, Long>> countFuture = CompletableFuture.supplyAsync(() -> getCountRepliesForParents(parentIds));
        CompletableFuture<Map<Long, Long>> reactionCountFuture = CompletableFuture.supplyAsync(() -> getCountReactionComments(parentIds));
        CompletableFuture<Set<Long>> reactedFuture = CompletableFuture.supplyAsync(() -> getUserReactedCommentIds(userId, parentIds));
        CompletableFuture.allOf(countFuture, reactionCountFuture, reactedFuture).join();

        Map<Long, Long> countMap = countFuture.join();
        Map<Long, Long> reactionCountMap = reactionCountFuture.join();
        Set<Long> reactedIds = reactedFuture.join();

        return comments.stream().map(comment -> {
            Long childCommentCount = countMap.getOrDefault(comment.getId(), 0L);
            Long reactionCount = reactionCountMap.getOrDefault(comment.getId(), 0L);
            boolean isReacted = reactedIds.contains(comment.getId());
            return commentMapper.toCommentBaseResponse(comment, childCommentCount, reactionCount, isReacted);
        }).toList();
    }

    private Map<Long, Long> getCountRepliesForParents(List<Long> parentIds) {
        if (parentIds.isEmpty()) return Map.of();
        List<Object[]> counts = commentRepository.countRepliesForParents(parentIds);
        return counts.stream()
                .collect(Collectors.toMap(
                        row -> (Long) row[0],
                        row -> (Long) row[1]
                ));
    }

    private Map<Long, Long> getCountReactionComments(List<Long> commentIds) {
        return reactionService.getReactionCounts(ReactionTargetType.COMMENT, commentIds);
    }

    private Set<Long> getUserReactedCommentIds(Long userId, List<Long> commentIds) {
        return reactionService.getUserReactedTargetIds(ReactionTargetType.COMMENT, userId, commentIds);
    }
}














