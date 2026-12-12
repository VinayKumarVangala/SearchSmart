package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.ParameterSuggestion;
import com.searchsmart.model.SearchIntent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class IntentParameterServiceTest {

    @Test
    void parsesBestLaptopUnder8SeparatesStrictFromFlexibleAndWeightsSelectionAboveTyping() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 2000, 16);

        IntentParser parser = new IntentParser();
        ParameterSuggestionService paramService = new ParameterSuggestionService(dataStore);

        Optional<SearchIntent> parsed = parser.parse("best laptop under 8");
        assertThat(parsed).isPresent();
        SearchIntent intent = parsed.get();
        assertThat(intent.category()).isEqualTo("Laptops");
        assertThat(intent.parameter()).isEqualTo("BUDGET");
        assertThat(intent.operator()).isEqualTo("UNDER");
        assertThat(intent.numericPrefix()).isEqualTo("8");

        // User typed 85k twice, but explicitly SELECTED 80k once -> 80k must rank above 85k
        UserProfile profile = new UserProfile("tester", false);
        Instant now = Instant.now();
        profile.recordParameterTyped("Laptops", 85000, now);
        profile.recordParameterTyped("Laptops", 85000, now);
        profile.recordParameterSelection("Laptops", 80000, now);

        ParameterSuggestionService.ParameterCompletionResult result = paramService.suggest(intent, profile);

        assertThat(result.strictPrefixCompletions()).isNotEmpty();
        assertThat(result.strictPrefixCompletions()).allMatch(ParameterSuggestion::strictPrefixMatch);
        assertThat(result.strictPrefixCompletions())
                .allMatch(s -> ParameterSuggestionService.formatCompact(s.numericValueInr()).startsWith("8"));
        assertThat(result.strictPrefixCompletions().get(0).numericValueInr()).isEqualTo(80000);
        assertThat(result.strictPrefixCompletions().get(0).inventoryConfirmed()).isTrue();
        assertThat(result.strictPrefixCompletions().get(0).matchingProductCount()).isGreaterThan(0);

        // Flexible alternatives must NOT be marked strictPrefixMatch
        assertThat(result.flexibleAlternatives()).isNotEmpty();
        assertThat(result.flexibleAlternatives()).noneMatch(ParameterSuggestion::strictPrefixMatch);
    }
}
