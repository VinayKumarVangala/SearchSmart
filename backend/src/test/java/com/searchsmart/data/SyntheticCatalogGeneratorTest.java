package com.searchsmart.data;

import com.searchsmart.model.SearchTerm;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SyntheticCatalogGeneratorTest {

    @Test
    void generatesAtLeastTenThousandUniqueNormalizedTermsDeterministically() {
        SyntheticCatalogGenerator.GeneratedDataset first = SyntheticCatalogGenerator.generate(20260412L, 12000);
        SyntheticCatalogGenerator.GeneratedDataset second = SyntheticCatalogGenerator.generate(20260412L, 12000);

        assertThat(first.dictionary().size()).isGreaterThanOrEqualTo(10_000);
        assertThat(first.dictionary().size()).isEqualTo(second.dictionary().size());
        assertThat(first.products().size()).isEqualTo(second.products().size());
        assertThat(first.products()).allMatch(p -> p.synthetic());

        Set<String> uniqueNormalized = new HashSet<>();
        for (SearchTerm term : first.dictionary()) {
            assertThat(term.normalizedText()).isNotBlank();
            assertThat(uniqueNormalized.add(term.normalizedText()))
                    .as("Duplicate normalized term detected: %s", term.normalizedText())
                    .isTrue();
        }
        assertThat(uniqueNormalized.size()).isEqualTo(first.dictionary().size());

        // Verify deterministic canonical dictionary ordering
        for (int i = 1; i < first.dictionary().size(); i++) {
            String prev = first.dictionary().get(i - 1).normalizedText();
            String curr = first.dictionary().get(i).normalizedText();
            assertThat(prev.compareTo(curr)).isLessThan(0);
        }

        // Verify showcase multi-word phrases and categories exist
        assertThat(uniqueNormalized).contains("wireless headphones", "best laptop under 80k", "skin care sunscreen spf 50");
        assertThat(first.productCountsByCategory().keySet())
                .contains("Laptops", "Smartphones", "Audio", "Hair Care", "Skin Care", "Home Appliances");
    }
}
