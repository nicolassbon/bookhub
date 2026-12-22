package com.bookhub.library.application;

import java.util.UUID;

/** New bytes were written; they must go away if the transaction does not commit. */
public record BookFileStored(UUID storageKey) {}
