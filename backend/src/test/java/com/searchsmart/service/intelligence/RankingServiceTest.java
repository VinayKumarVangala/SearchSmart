package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.TermType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RankingServiceTest {

    @Test
    void enforcesHardExactPrefixFilterProductDeduplicationAndTopKOrdering() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 2000, 16);

        ActivityStatsService stats = new ActivityStatsService(dataStore, props);
        stats.seedSyntheticBaselineActivity();
        UserProfileService profiles = new UserProfileService(dataStore);
        profiles.seedSyntheticDemoUsers();
        RelationshipGraphService graph = new RelationshipGraphService(dataStore);
        graph.buildGraphOnce();
        RankingService ranking = new RankingService(dataStore, stats, profiles, graph, props);

        List<SearchTerm> mixedCandidates = new ArrayList<>(
                dataStore.getTrieIndex().findExactPrefixCandidates("wireless").matchedTermIds()
                        .stream().map(dataStore::getTerm).toList()
        );
        // Deliberately inject a non-prefix term to prove hard exact-prefix filter rejects it
        mixedCandidates.add(new SearchTerm(999999, "Non Matching Laptop", "non matching laptop", 1, TermType.PHRASE));

        List<SearchCandidate> ranked = ranking.rankExactPrefixCandidates(
                "wireless",
                mixedCandidates,
                profiles.getOrCreateProfile("demo-audio-lover"),
                5
        );

        assertThat(ranked).hasSizeLessThanOrEqualTo(5).isNotEmpty();
        assertThat(ranked).allMatch(c -> c.normalizedText().startsWith("wireless"));

        // Verify unique products (deduplication) and descending score order
        Set<Integer> seenProducts = new HashSet<>();
        for (int i = 0; i < ranked.size(); i++) {
            assertThat(seenProducts.add(ranked.get(i).productId())).isTrue();
            if (i > 0) {
                assertThat(ranked.get(i - 1).score()).isGreaterThanOrEqualTo(ranked.get(i).score());
            }
        }
    }
}
