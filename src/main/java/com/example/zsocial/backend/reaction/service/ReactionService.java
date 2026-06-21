package com.example.zsocial.backend.reaction.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Pageable;

import com.example.zsocial.backend.common.api.CommonPage;
import com.example.zsocial.backend.reaction.dto.request.ReactionToggleRequest;
import com.example.zsocial.backend.reaction.dto.response.ReactorsResponse;
import com.example.zsocial.backend.reaction.model.enums.ReactionTargetType;

public interface ReactionService {

    void toggleReaction(ReactionToggleRequest request);

    Map<Long, Long> getReactionCounts(ReactionTargetType targetType, List<Long> targetIds);

    Set<Long> getUserReactedTargetIds(ReactionTargetType targetType, Long userId, List<Long> targetIds);

    CommonPage<ReactorsResponse> getReactors(ReactionTargetType targetType, Long targetId, Pageable pageable);

}
