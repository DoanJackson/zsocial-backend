package com.example.zsocial.backend.posts.service.impl;

import com.example.zsocial.backend.comment.repository.CommentRepository;
import com.example.zsocial.backend.common.api.CommonPage;
import com.example.zsocial.backend.common.api.CursorResponse;
import com.example.zsocial.backend.common.api.ResultCode;
import com.example.zsocial.backend.common.dto.PaginationRequest;
import com.example.zsocial.backend.common.exception.ApiException;
import com.example.zsocial.backend.common.exception.Asserts;
import com.example.zsocial.backend.common.utils.PaginationUtils;
import com.example.zsocial.backend.common.utils.SecurityUtils;
import com.example.zsocial.backend.infrastructure.filestorage.dto.UploadFileResult;
import com.example.zsocial.backend.media.dto.enums.MediaTarget;
import com.example.zsocial.backend.media.mapper.MediaMapper;
import com.example.zsocial.backend.media.model.Media;
import com.example.zsocial.backend.media.repository.MediaRepository;
import com.example.zsocial.backend.media.service.MediaService;
import com.example.zsocial.backend.posts.dto.request.CursorPostsRequest;
import com.example.zsocial.backend.posts.dto.request.PostsCreateRequest;
import com.example.zsocial.backend.posts.dto.request.PostsSearchRequest;
import com.example.zsocial.backend.posts.dto.request.PostsUpdateRequest;
import com.example.zsocial.backend.posts.dto.response.PostResponse;
import com.example.zsocial.backend.posts.dto.response.PostsCreatedPayload;
import com.example.zsocial.backend.posts.dto.response.PostsDetailResponse;
import com.example.zsocial.backend.posts.event.PostsCreatedEvent;
import com.example.zsocial.backend.posts.event.PostsDeleteEvent;
import com.example.zsocial.backend.posts.mapper.PostsMapper;
import com.example.zsocial.backend.posts.model.Posts;
import com.example.zsocial.backend.posts.model.enums.PostStatus;
import com.example.zsocial.backend.posts.repository.PostsRepository;
import com.example.zsocial.backend.posts.repository.specification.PostsSpecification;
import com.example.zsocial.backend.posts.service.PostsAiService;
import com.example.zsocial.backend.posts.service.PostsService;
import com.example.zsocial.backend.reaction.model.enums.ReactionTargetType;
import com.example.zsocial.backend.reaction.repository.ReactionRepository;
import com.example.zsocial.backend.reaction.service.ReactionService;
import com.example.zsocial.backend.security.component.UserPrinciple;
import com.example.zsocial.backend.users.model.enums.RoleType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PostsServiceImpl implements PostsService {

    private final ApplicationEventPublisher eventPublisher;

    private final TransactionTemplate transactionTemplate;

    private final MediaService mediaService;
    private final ReactionService reactionService;
    private final PostsAiService postsAiService;

    private final PostsRepository postsRepository;
    private final CommentRepository commentRepository;
    private final MediaRepository mediaRepository;

    private final PostsMapper postsMapper;

    @Override
    public void createPost(PostsCreateRequest request) {
//        1. xu ly upload file neu co
        String folder_id = UUID.randomUUID().toString();
        List<UploadFileResult> uploadedFiles = uploadFile(folder_id, request.getFiles());

//        2. luu thong tin file và bài post vao database
        try {
            Posts result = transactionTemplate.execute(status -> {
                Posts post = postsMapper.toPosts(request, SecurityUtils.getCurrentUserId());
                post.setFolderId(UUID.fromString(folder_id));
                Posts savedPost = postsRepository.save(post);
                mediaService.attachMediasToEntity(uploadedFiles, MediaTarget.POST, savedPost.getId());
                return savedPost;
            });

            eventPublisher.publishEvent(new PostsCreatedEvent(PostsCreatedPayload.builder()
                    .postId(result.getId())
                    .title(result.getTitle())
                    .content(result.getContent())
                    .status(result.getStatus())
                    .createdAt(result.getCreatedAt())
                    .build()));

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
    public void updatePost(Long postId, PostsUpdateRequest request) {
        Posts post = postsRepository.findByIdAndUserId(postId, SecurityUtils.getCurrentUserId())
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Post not found"));

        String folder_id = post.getFolderId().toString();
        List<UploadFileResult> uploadedFiles = uploadFile(folder_id, request.getNewFiles());
//        Luu cac file bi delete de xoa sau khi cap nhat thanh cong
        List<String> filesToDelete = new ArrayList<>();
        try {
//            cap nhat thong tin bai post va media trong transaction
            transactionTemplate.execute(status -> {
                postsMapper.updatePostsFromRequest(request, post);
                filesToDelete.addAll(mediaService.processMediaUpdate(post.getMedias(), request.getKeptMediaIds(), uploadedFiles));
                postsRepository.save(post);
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
//        xoa file bi delete
        mediaService.cleanupFilesAsync(filesToDelete);
    }

    @Override
    public void deletePost(Long postId) {
        boolean isOwner = postsRepository.existsByIdAndUserId(postId, SecurityUtils.getCurrentUserId());
        if (!isOwner) {
            throw new ApiException(ResultCode.FORBIDDEN, "You are not allowed to delete this post");
        }
        List<Media> mediaList = mediaRepository.findAllByPostId(postId);
        List<Long> mediaIds = mediaList.stream().map(Media::getId).toList();
        List<String> fileNamesToDelete = mediaList.stream().map(Media::getCloudName).toList();
        transactionTemplate.execute(status -> {
            postsRepository.deletePostById(postId);
            mediaRepository.deleteAllByIdInBatch(mediaIds);
            return null;
        });
        mediaService.cleanupFilesAsync(fileNamesToDelete);
        eventPublisher.publishEvent(new PostsDeleteEvent(postId));
    }

    @Override
    public PostsDetailResponse getPostDetail(Long postId) {
        Posts post = postsRepository.findById(postId)
                .orElseThrow(() -> new ApiException(ResultCode.NOT_FOUND, "Post not found"));
        if (!canUserViewPost(post)) {
            throw new ApiException(ResultCode.FORBIDDEN, "You are not allowed to view this post");
        }
        Long commentCount = commentRepository.countByPostId(postId);
        return postsMapper.toPostsDetailResponse(post, post.getMedias(), commentCount);
    }

    @Override
    public CursorResponse<PostResponse> getFriendsPostsCursor(Long userId, CursorPostsRequest request) {

        Pageable limit = PageRequest.of(0, request.getSize());
        Slice<Posts> postsSlice;
        if (request.getLastPostId() == null) {
            postsSlice = postsRepository.findFriendPostsFirstPage(userId, limit);
        } else {
            postsSlice = postsRepository.findFriendPostsNextPage(userId, request.getLastPostId(), limit);
        }
        return getPostsCursorResponse(postsSlice);
    }

    @Override
    public CursorResponse<PostResponse> getSuggestedPostsCursor(Long userId, CursorPostsRequest request) {
        Pageable limit = PageRequest.of(0, request.getSize());
        Slice<Posts> postsSlice;
        if (request.getLastPostId() == null) {
            postsSlice = postsRepository.findSuggestPostsFirstPage(userId, limit);
        } else {
            postsSlice = postsRepository.findSuggestedPostsNextPage(userId, request.getLastPostId(), limit);
        }
        return getPostsCursorResponse(postsSlice);
    }

    // @Override
    // public CursorResponse<PostResponse> searchPosts(PostsSearchRequest searchRequest) {
    //     List<Specification<Posts>> specs = new ArrayList<>();
    //     specs.add(PostsSpecification.filterByKeyword(searchRequest.getKeyword()));
    //     specs.add(PostsSpecification.filterByDateRange(searchRequest.getFromDate(), searchRequest.getToDate()));
    //     specs.add(PostsSpecification.filterByStatus(List.of(PostStatus.PUBLIC)));
    //     specs.add(PostsSpecification.filterByCursor(searchRequest.getLastPostId()));

    //     PaginationRequest request = new PaginationRequest(0, searchRequest.getSize(), "id", Sort.Direction.DESC);
    //     Pageable pageable = PaginationUtils.getPageable(request);
    //     Slice<Posts> postsSlice = postsRepository.findAll(Specification.allOf(specs), pageable);
    //     return getPostsCursorResponse(postsSlice);
    // }
    @Override
    public CommonPage<PostResponse> searchPosts(PostsSearchRequest searchRequest, Pageable pageable) {

        List<Long> matchedPostIds = postsAiService.searchWithPagination(searchRequest, pageable);

        if (matchedPostIds.isEmpty()) {
            return CommonPage.empty();
        }
        // String idString = matchedPostIds.stream()
        //         .map(String::valueOf)
        //         .collect(Collectors.joining(","));
        // List<Posts> posts = postsRepository.findAllByIdInWithOrder(matchedPostIds, idString);

        int limit = pageable.getPageSize();
        int offset = pageable.getPageNumber() * limit;
        List<Posts> posts = postsRepository.findAllById(matchedPostIds);
        Map<Long, Posts> postMap = posts.stream()
                .collect(Collectors.toMap(Posts::getId, post -> post));

        List<Posts> sortedPosts = matchedPostIds.stream()
                .map(postMap::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        boolean hasNext = matchedPostIds.size() == searchRequest.getSize();

        Page<Posts> pageResult = new PageImpl<>(sortedPosts, pageable, hasNext ? offset + limit + 1 : offset + sortedPosts.size());

        return getPostsPageResponse(pageResult, pageable);
    }

    @Override
    public CommonPage<PostResponse> getUserPosts(Long userId, Pageable pageable) {
        boolean isOwner = Objects.equals(SecurityUtils.getCurrentUserId(), userId);
        List<Specification<Posts>> specs = new ArrayList<>();
        specs.add(PostsSpecification.filterByUserId(userId));
        if (!isOwner) {
            specs.add(PostsSpecification.filterByStatus(List.of(PostStatus.PUBLIC)));
        } else {
            specs.add(PostsSpecification.filterByStatus(List.of(PostStatus.PUBLIC, PostStatus.ARCHIVED)));
        }
        Page<Posts> page = postsRepository.findAll(Specification.allOf(specs), pageable);
        return getPostsPageResponse(page, pageable);
    }

    private boolean canUserViewPost(Posts post) {
        UserPrinciple user = SecurityUtils.getUserPrinciple();
        boolean isAdmin = user != null && user.getRole().equals(RoleType.ADMIN.name());
        if (isAdmin) return true;
        boolean isOwner = user != null && post.getUser().getId() == user.getUserId();
        if (post.getStatus() == PostStatus.ARCHIVED || post.getStatus() == PostStatus.BANNED) {
            return isOwner;
        }
        return true;
    }

    private List<UploadFileResult> uploadFile(String folder_id, List<MultipartFile> files) {
        return mediaService.uploadFilesParallel(files, "posts/" + folder_id + "/");
    }

    private CursorResponse<PostResponse> getPostsCursorResponse(Slice<Posts> postsSlice) {
        List<PostResponse> posts = getPostResponses(postsSlice.getContent());
        Long lastPostId = postsSlice.isEmpty() ? null : posts.getLast().getId();
        String nextCursor = !postsSlice.hasNext() ? null : lastPostId.toString();
        return new CursorResponse<>(posts, nextCursor, postsSlice.hasNext());
    }

    private CommonPage<PostResponse> getPostsPageResponse(Page<Posts> page, Pageable pageable) {
        List<PostResponse> posts = getPostResponses(page.getContent());
        return new CommonPage<>(posts, page.getTotalPages(), page.getTotalElements(), pageable.getPageSize(), page.getNumber(), page.isEmpty());
    }

    private List<PostResponse> getPostResponses(List<Posts> posts) {
        if (posts.isEmpty()) return List.of();
        List<Long> postIds = posts.stream().map(Posts::getId).toList();
        Long userId = SecurityUtils.getCurrentUserId();

        CompletableFuture<Map<Long, List<Media>>> mediaFuture = CompletableFuture.supplyAsync(() -> getMapMediaPostIds(postIds));
        CompletableFuture<Map<Long, Long>> countFuture = CompletableFuture.supplyAsync(() -> getCountCommentPosts(postIds));
        CompletableFuture<Map<Long, Long>> reactionFuture = CompletableFuture.supplyAsync(() -> getCountReactionPosts(postIds));
        CompletableFuture<Set<Long>> reactedFuture = CompletableFuture.supplyAsync(() -> getUserReactedPostIds(userId, postIds));
        CompletableFuture.allOf(mediaFuture, countFuture, reactionFuture, reactedFuture).join();

        Map<Long, List<Media>> mediaMap = mediaFuture.join();
        Map<Long, Long> countMap = countFuture.join();
        Map<Long, Long> reactionMap = reactionFuture.join();
        Set<Long> reactedIds = reactedFuture.join();

        return posts.stream().map(post -> {
            List<Media> mediaList = mediaMap.getOrDefault(post.getId(), List.of());
            Long commentCount = countMap.getOrDefault(post.getId(), 0L);
            Long reactionCount = reactionMap.getOrDefault(post.getId(), 0L);
            boolean isReacted = reactedIds.contains(post.getId());
            return postsMapper.toPostResponse(post, mediaList, commentCount, reactionCount, isReacted);
        }).toList();
    }

    private Map<Long, Long> getCountCommentPosts(List<Long> postIds) {
        if (postIds.isEmpty()) return Map.of();
        List<Object[]> commentCounts = commentRepository.countByPostIds(postIds);
        return commentCounts.stream().collect(Collectors.toMap(
                row -> (Long) row[0],
                row -> (Long) row[1]
        ));
    }

    private Map<Long, Long> getCountReactionPosts(List<Long> postIds) {
        return reactionService.getReactionCounts(ReactionTargetType.POST, postIds);
    }

    private Set<Long> getUserReactedPostIds(Long userId, List<Long> postIds) {
        return reactionService.getUserReactedTargetIds(ReactionTargetType.POST, userId, postIds);
    }

    private Map<Long, List<Media>> getMapMediaPostIds(List<Long> postIds) {
        if (postIds.isEmpty()) return Map.of();
        List<Object[]> mediaPost = mediaRepository.findAllByPostIds(postIds);
        return mediaService.groupMediaByParentId(mediaPost);
    }

}
