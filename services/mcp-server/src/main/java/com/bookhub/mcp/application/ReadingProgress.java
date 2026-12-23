package com.bookhub.mcp.application;

public record ReadingProgress(
    String entryId, int pagesRead, Integer completionPercentage, ReadingState readingState) {}
