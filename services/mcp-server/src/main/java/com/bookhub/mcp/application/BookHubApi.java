package com.bookhub.mcp.application;

import java.util.List;
import java.util.UUID;

/** What an assistant may do in BookHub. Knows nothing about MCP, HTTP or any AI vendor. */
public interface BookHubApi {

  List<BookSummary> searchBooks(String query, Integer limit);

  BookDetail getBook(UUID bookId);

  List<LibraryEntry> listLibrary(ReadingState state, Integer finishedYear);

  LibrarySummary getLibrarySummary();

  YearlyGoal getYearlyGoal(Integer year);

  LibraryEntry addBook(UUID bookId, ReadingState initialState);

  LibraryEntry changeReadingState(UUID entryId, ReadingState state);

  ReadingProgress updateProgress(UUID entryId, int pagesRead);
}
