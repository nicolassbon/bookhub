package com.bookhub.library.web.library;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SaveReadingPositionRequest(
    @NotBlank @Size(max = 2000) String location,
    @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double fraction) {}
