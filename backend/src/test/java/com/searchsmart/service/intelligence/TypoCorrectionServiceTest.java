package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.SuggestionSource;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TypoCorrectionServiceTest {

    @Test
    void triggersOnlyWhenExactMatchesAreInsufficientAndFindsCloseEdits() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 12000, 16);

        ActivityStatsService stats = new ActivityStatsService(dataStore, props);
        TypoCorrectionService typoService = new TypoCorrectionService(dataStore, stats, props);
        typoService.buildFirstCharBucketsOnce();

        assertThat(typoService.shouldTrigger("wireless", 5)).isFalse();
        assertThat(typoService.shouldTrigger("ab", 0)).isFalse();
        assertThat(typoService.shouldTrigger("wirelesz", 0)).isTrue();

        List<SearchCandidate> corrections = typoService.findTypoSuggestions("wirelesz", Set.of());
        assertThat(corrections).isNotEmpty();
        assertThat(corrections).allMatch(c -> c.source() == SuggestionSource.TYPO_CORRECTION);
        assertThat(corrections).allMatch(c -> c.editDistance() != null && c.editDistance() <= 2);
        assertThat(corrections.get(0).normalizedText()).startsWith("wireless");

        // Verify broken spaces + typos ("sam sng" -> "samsung", "s a m   s u n g" -> "samsung", "m i c s r" -> "microsoft")
        assertThat(typoService.resolveCorrectedPrefix("sam sng"))
                .isPresent()
                .get()
                .extracting(TypoCorrectionService.CorrectedQuery::correctedPrefix)
                .isEqualTo("samsung");

        assertThat(typoService.resolveCorrectedPrefix("s a m s u n g"))
                .isPresent()
                .get()
                .extracting(TypoCorrectionService.CorrectedQuery::correctedPrefix)
                .isEqualTo("samsung");

        assertThat(typoService.resolveCorrectedPrefix("m i c s r"))
                .isPresent()
                .get()
                .extracting(TypoCorrectionService.CorrectedQuery::correctedPrefix)
                .isEqualTo("microsoft");
    }
}
