package com.bookhub.library.application.error;

public class BookFileNotFoundException extends RuntimeException {
  public BookFileNotFoundException(final String message) {
    super(message);
  }
}
