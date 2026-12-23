package com.bookhub.mcp.web;

import com.bookhub.mcp.application.BookDetail;
import com.bookhub.mcp.application.BookHubApi;
import com.bookhub.mcp.application.BookHubException;
import com.bookhub.mcp.application.BookSummary;
import com.bookhub.mcp.application.LibraryEntry;
import com.bookhub.mcp.application.LibrarySummary;
import com.bookhub.mcp.application.ReadingProgress;
import com.bookhub.mcp.application.ReadingState;
import com.bookhub.mcp.application.YearlyGoal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

/**
 * The tools every MCP client sees. Identifiers are plain text parameters because some clients
 * reject schemas with less common formats such as {@code uuid}.
 */
@Component
@RequiredArgsConstructor
public class BookHubTools {

  private static final String ENTRY_ID = "entryId of the library entry, as given by list_library";
  private static final String BOOK_ID = "id of the book, as given by search_books";

  private final BookHubApi bookHubApi;

  @McpTool(
      name = "search_books",
      description = "Search the BookHub catalog by title or author. Returns the id of each book.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Search books",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<BookSummary> searchBooks(
      @McpToolParam(description = "Title or author, at least 2 characters") final String query,
      @McpToolParam(description = "Most books to return, 1 to 100; 20 if omitted", required = false)
          final Integer limit) {
    return bookHubApi.searchBooks(query, limit);
  }

  @McpTool(
      name = "get_book",
      description = "Get the author, ISBN and publication year of one book.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Book detail",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public BookDetail getBook(@McpToolParam(description = BOOK_ID) final String bookId) {
    return bookHubApi.getBook(parseId("bookId", bookId));
  }

  @McpTool(
      name = "list_library",
      description =
          "List the reader's books with their state, pages read and dates. "
              + "Returns the entryId that the tools that change the library need.",
      annotations =
          @McpTool.McpAnnotations(
              title = "My library",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public List<LibraryEntry> listLibrary(
      @McpToolParam(description = "Only books in this state", required = false)
          final ReadingState state,
      @McpToolParam(description = "Only books finished in this year", required = false)
          final Integer finishedYear) {
    return bookHubApi.listLibrary(state, finishedYear);
  }

  @McpTool(
      name = "library_summary",
      description = "Count the reader's books: total, want to read, reading and read.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Library summary",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public LibrarySummary librarySummary() {
    return bookHubApi.getLibrarySummary();
  }

  @McpTool(
      name = "yearly_goal",
      description = "Get how many books the reader wants to finish in a year and the progress.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Yearly goal",
              readOnlyHint = true,
              destructiveHint = false,
              idempotentHint = true,
              openWorldHint = false))
  public YearlyGoal yearlyGoal(
      @McpToolParam(description = "Year; the current one if omitted", required = false)
          final Integer year) {
    return bookHubApi.getYearlyGoal(year);
  }

  @McpTool(
      name = "add_book",
      description = "Add a book of the catalog to the reader's library.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Add a book",
              readOnlyHint = false,
              destructiveHint = false,
              idempotentHint = false,
              openWorldHint = false))
  public LibraryEntry addBook(
      @McpToolParam(description = BOOK_ID) final String bookId,
      @McpToolParam(description = "Initial state; WANT_TO_READ if omitted", required = false)
          final ReadingState state) {
    return bookHubApi.addBook(
        parseId("bookId", bookId), state == null ? ReadingState.WANT_TO_READ : state);
  }

  @McpTool(
      name = "change_reading_state",
      description =
          "Move a book of the library to another state. READ marks it as finished today "
              + "and sets its progress to the last page.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Change reading state",
              readOnlyHint = false,
              destructiveHint = true,
              idempotentHint = true,
              openWorldHint = false))
  public LibraryEntry changeReadingState(
      @McpToolParam(description = ENTRY_ID) final String entryId,
      @McpToolParam(description = "New state") final ReadingState state) {
    return bookHubApi.changeReadingState(parseId("entryId", entryId), require("state", state));
  }

  @McpTool(
      name = "update_progress",
      description =
          "Record how many pages of a book have been read in total, not since the last time. "
              + "The state follows: the first pages start the book and the last one finishes it.",
      annotations =
          @McpTool.McpAnnotations(
              title = "Update progress",
              readOnlyHint = false,
              destructiveHint = true,
              idempotentHint = true,
              openWorldHint = false))
  public ReadingProgress updateProgress(
      @McpToolParam(description = ENTRY_ID) final String entryId,
      @McpToolParam(description = "Total pages read so far, 0 or more") final Integer pagesRead) {
    return bookHubApi.updateProgress(parseId("entryId", entryId), require("pagesRead", pagesRead));
  }

  /** Clients are not forced to respect the schema, so required arguments can still be missing. */
  private static <T> T require(final String name, final T value) {
    if (value == null) {
      throw new BookHubException(name + " is required.");
    }
    return value;
  }

  private static UUID parseId(final String name, final String value) {
    try {
      return UUID.fromString(require(name, value));
    } catch (IllegalArgumentException invalid) {
      throw new BookHubException(name + " is not a valid identifier: look it up first.");
    }
  }
}
