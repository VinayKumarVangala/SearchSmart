package com.searchsmart.service.intelligence;

import com.searchsmart.model.SearchIntent;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses structured budget/parameter queries such as:
 * - "best laptop under 8"
 * - "gaming laptop below 12"
 * - "smartphone under 30k"
 * - "wireless headphones under 5"
 * into a typed SearchIntent object.
 */
@Service
public class IntentParser {

    private static final Pattern BUDGET_PATTERN = Pattern.compile(
            "^(.*?)\\b(under|below|less than|upto|up to|max|around)\\s+(\\d{1,6})(k)?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, String> CATEGORY_KEYWORDS = Map.ofEntries(
            Map.entry("laptop", "Laptops"),
            Map.entry("laptops", "Laptops"),
            Map.entry("notebook", "Laptops"),
            Map.entry("ultrabook", "Laptops"),
            Map.entry("macbook", "Laptops"),
            Map.entry("phone", "Smartphones"),
            Map.entry("smartphone", "Smartphones"),
            Map.entry("smartphones", "Smartphones"),
            Map.entry("mobile", "Smartphones"),
            Map.entry("iphone", "Smartphones"),
            Map.entry("headphone", "Audio"),
            Map.entry("headphones", "Audio"),
            Map.entry("earbud", "Audio"),
            Map.entry("earbuds", "Audio"),
            Map.entry("audio", "Audio"),
            Map.entry("shampoo", "Hair Care"),
            Map.entry("hair", "Hair Care"),
            Map.entry("serum", "Skin Care"),
            Map.entry("skincare", "Skin Care"),
            Map.entry("skin", "Skin Care"),
            Map.entry("sunscreen", "Skin Care"),
            Map.entry("fryer", "Home Appliances"),
            Map.entry("fridge", "Home Appliances"),
            Map.entry("refrigerator", "Home Appliances"),
            Map.entry("washer", "Home Appliances"),
            Map.entry("ac", "Home Appliances"),
            Map.entry("microwave", "Home Appliances"),
            Map.entry("purifier", "Home Appliances"),
            Map.entry("appliance", "Home Appliances"),
            Map.entry("tv", "Televisions"),
            Map.entry("television", "Televisions"),
            Map.entry("camera", "Cameras"),
            Map.entry("dslr", "Cameras"),
            Map.entry("shoes", "Footwear"),
            Map.entry("sneakers", "Footwear"),
            Map.entry("watch", "Wearables"),
            Map.entry("smartwatch", "Wearables"),
            Map.entry("sofa", "Furniture & Decor"),
            Map.entry("mattress", "Furniture & Decor"),
            Map.entry("guitar", "Musical Instruments"),
            Map.entry("helmet", "Automotive"),
            Map.entry("suitcase", "Travel & Luggage"),
            Map.entry("perfume", "Personal Care"),
            Map.entry("mouse", "Accessories"),
            Map.entry("keyboard", "Accessories"),
            Map.entry("ssd", "Accessories")
    );

    public Optional<SearchIntent> parse(String normalizedQuery) {
        if (normalizedQuery == null || normalizedQuery.isBlank()) {
            return Optional.empty();
        }
        // Fast O(L) guard: skip regex entirely when query has no digits
        boolean hasDigit = false;
        for (int i = 0; i < normalizedQuery.length(); i++) {
            char ch = normalizedQuery.charAt(i);
            if (ch >= '0' && ch <= '9') {
                hasDigit = true;
                break;
            }
        }
        if (!hasDigit) {
            return Optional.empty();
        }
        String trimmed = normalizedQuery.trim();
        Matcher matcher = BUDGET_PATTERN.matcher(trimmed);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        String prefixPhrase = matcher.group(1).trim();
        String rawOperator = matcher.group(2).toUpperCase().replace(' ', '_');
        String numericPrefix = matcher.group(3);
        String explicitUnit = matcher.group(4) != null ? "K" : "";

        String detectedCategory = detectCategory(prefixPhrase);
        if (detectedCategory == null) {
            return Optional.empty();
        }

        return Optional.of(new SearchIntent(
                "PRODUCT_SEARCH",
                detectedCategory,
                "BUDGET",
                rawOperator,
                numericPrefix,
                explicitUnit.isEmpty() ? "INR" : explicitUnit,
                prefixPhrase + " " + matcher.group(2).toLowerCase()
        ));
    }

    private static String detectCategory(String prefixPhrase) {
        String[] tokens = prefixPhrase.toLowerCase().split("\\s+");
        for (int i = tokens.length - 1; i >= 0; i--) {
            String matched = CATEGORY_KEYWORDS.get(tokens[i]);
            if (matched != null) {
                return matched;
            }
        }
        return null;
    }
}
