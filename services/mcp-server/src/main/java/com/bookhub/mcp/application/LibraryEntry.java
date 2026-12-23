package com.bookhub.mcp.application;

public record LibraryEntry(
    String entryId,
    String bookId,
    Book book,
    ReadingState state,
    Progress progress,
    String startedAt,
    String finishedAt,
    String addedAt) {

  public record Book(String title, Integer pageCount) {}

  public record Progress(int pagesRead, Integer percentage) {}
}
