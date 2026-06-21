package com.example.zsocial.backend.reaction.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.zsocial.backend.reaction.handler.ReactionTargetHandler;
import com.example.zsocial.backend.reaction.model.enums.ReactionTargetType;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Configuration
public class ReactionConfig {

    @Bean
    public Map<ReactionTargetType, ReactionTargetHandler> reactionTargetHandlerMap(List<ReactionTargetHandler> handlers) {
        return handlers.stream()
                .collect(Collectors.toMap(ReactionTargetHandler::getTargetType, Function.identity()));
    }

}
