package com.searchsmart.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

/**
 * Client event recorded when a user clicks or presses Enter on a suggestion or parameter value.
 * Clients cannot supply ranking scores; the backend validates all canonical IDs.
 */
public record SelectionRequest(
        @NotBlank(message = "userId is required")
        String userId,
        @Positive(message = "termId must be positive when provided")
        Integer termId,
        @Positive(message = "productId must be positive when provided")
        Integer productId,
        String query,
        String parameterCategory,
        @Positive(message = "selectedParameterValueInr must be positive when provided")
        Integer selectedParameterValueInr
) {
}
