package com.bookhub.library.application.error;

public class BookFileStorageException extends RuntimeException {
  public BookFileStorageException(final String message, final Throwable cause) {
    super(message, cause);
  }
}
