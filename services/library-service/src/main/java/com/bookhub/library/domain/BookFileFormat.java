package com.bookhub.library.domain;

public enum BookFileFormat {
  EPUB("application/epub+zip"),
  PDF("application/pdf");

  private final String mediaType;

  BookFileFormat(final String mediaType) {
    this.mediaType = mediaType;
  }

  public String mediaType() {
    return mediaType;
  }
}
