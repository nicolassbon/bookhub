package com.bookhub.mcp.application;

public record BookDetail(
    String id,
    String title,
    String authorName,
    String isbn13,
    Integer publishedYear,
    String coverUrl) {}
