package com.bookhub.library.application.error;

public class UnsupportedBookFileException extends RuntimeException {
  public UnsupportedBookFileException(final String message) {
    super(message);
  }
}
