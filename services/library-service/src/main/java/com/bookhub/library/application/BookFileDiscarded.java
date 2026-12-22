package com.bookhub.library.application;

import java.util.UUID;

/** Nothing refers to these bytes anymore once the transaction commits. */
public record BookFileDiscarded(UUID storageKey) {}
