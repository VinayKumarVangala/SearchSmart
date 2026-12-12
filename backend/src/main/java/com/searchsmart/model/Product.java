package com.searchsmart.model;

import java.util.Objects;

/**
 * Immutable canonical product record stored in the shared SearchDataStore.
 * All catalogue entries generated for the demo are explicitly tagged synthetic.
 */
public record Product(
        int id,
        String name,
        String brand,
        String category,
        int priceInr,
        boolean synthetic
) {
    public Product {
        if (id <= 0) {
            throw new IllegalArgumentException("Product id must be positive");
        }
        Objects.requireNonNull(name, "name must not be null");
        Objects.requireNonNull(brand, "brand must not be null");
        Objects.requireNonNull(category, "category must not be null");
        if (priceInr < 0) {
            throw new IllegalArgumentException("priceInr must be non-negative");
        }
    }
}
