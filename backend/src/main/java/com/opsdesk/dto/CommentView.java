package com.opsdesk.dto;

public record CommentView(
        Long id,
        Long authorId,
        String authorName,
        String body,
        boolean internal,
        String createdAt
) {}
