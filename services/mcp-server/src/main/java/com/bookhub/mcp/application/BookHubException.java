package com.bookhub.mcp.application;

/** A failure whose message is safe and useful for the assistant to read. */
public class BookHubException extends RuntimeException {

  public BookHubException(final String message) {
    super(message);
  }
}
