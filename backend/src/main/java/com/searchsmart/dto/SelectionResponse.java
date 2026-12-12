package com.searchsmart.dto;

/**
 * Confirmation returned after recording a selection event and updating shared activity/user state.
 */
public record SelectionResponse(
        boolean recorded,
        String userId,
        long profileVersion,
        Integer termId,
        Integer productId,
        Integer selectedParameterValueInr,
        String message
) {
}
