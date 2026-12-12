package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserProfileServiceTest {

    @Test
    void enforcesBoundedHistoryUserIsolationAndProfileVersionBump() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 500, 16);

        UserProfileService service = new UserProfileService(dataStore);
        UserProfile alice = service.getOrCreateProfile("alice");
        UserProfile bob = service.getOrCreateProfile("bob");
        long initialVersion = alice.getProfileVersion();

        // Add 25 selections for Alice -> Deque must stay bounded at MAX_RECENT_HISTORY (20)
        for (int i = 0; i < 25; i++) {
            SearchTerm term = dataStore.getDictionary().get(i);
            service.recordSelection("alice", term.id(), term.productId(), null, null);
        }

        assertThat(alice.getRecentTermIdsSnapshot()).hasSize(UserProfile.MAX_RECENT_HISTORY);
        assertThat(alice.getProfileVersion()).isGreaterThan(initialVersion);

        // Bob must remain completely unaffected by Alice's activity
        assertThat(bob.getRecentTermIdsSnapshot()).isEmpty();
        assertThat(bob.getCategoryCountsSnapshot()).isEmpty();
        Product firstProduct = dataStore.getProduct(dataStore.getDictionary().get(0).productId());
        assertThat(service.computeUserPreferenceScore(alice, firstProduct)).isGreaterThan(0.0);
        assertThat(service.computeUserPreferenceScore(bob, firstProduct)).isZero();
    }
}
