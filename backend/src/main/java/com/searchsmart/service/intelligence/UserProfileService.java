package com.searchsmart.service.intelligence;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.UserProfileSummary;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared thread-safe per-user profile store managing recent history (bounded Deque),
 * category/brand/product affinities, parameter preferences, and profileVersion.
 */
@Service
public class UserProfileService {

    private final SearchDataStore dataStore;
    private final ConcurrentHashMap<String, UserProfile> profiles = new ConcurrentHashMap<>();
    private volatile Clock clock = Clock.systemUTC();

    public UserProfileService(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    @PostConstruct
    public void seedSyntheticDemoUsers() {
        Instant now = clock.instant();

        // Anonymous user starts completely neutral
        profiles.computeIfAbsent("anonymous", id -> new UserProfile(id, false));

        // Synthetic demo persona 1: Laptop & ASUS/Apple buyer who prefers 80k-85k laptop budget
        UserProfile laptopPro = new UserProfile("demo-laptop-pro", true);
        seedSelectionsForBrandAndCategory(laptopPro, "ASUS", "Laptops", 3);
        seedSelectionsForBrandAndCategory(laptopPro, "Apple", "Laptops", 2);
        laptopPro.recordParameterSelection("Laptops", 80000, now.minusSeconds(120));
        laptopPro.recordParameterSelection("Laptops", 80000, now.minusSeconds(60));
        laptopPro.recordParameterSelection("Laptops", 85000, now.minusSeconds(300));
        profiles.put(laptopPro.getUserId(), laptopPro);

        // Synthetic demo persona 2: Sony & Bose audio enthusiast
        UserProfile audioLover = new UserProfile("demo-audio-lover", true);
        seedSelectionsForBrandAndCategory(audioLover, "Sony", "Audio", 4);
        seedSelectionsForBrandAndCategory(audioLover, "Bose", "Audio", 2);
        audioLover.recordParameterSelection("Audio", 25000, now.minusSeconds(180));
        profiles.put(audioLover.getUserId(), audioLover);

        // Synthetic demo persona 3: Skin Care & Hair Care shopper
        UserProfile skincareFan = new UserProfile("demo-skincare-fan", true);
        seedSelectionsForBrandAndCategory(skincareFan, "Minimalist", "Skin Care", 3);
        seedSelectionsForBrandAndCategory(skincareFan, "L'Oreal", "Hair Care", 2);
        profiles.put(skincareFan.getUserId(), skincareFan);
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }

    public UserProfile getOrCreateProfile(String userId) {
        String safeId = (userId == null || userId.isBlank()) ? "anonymous" : userId.trim();
        return profiles.computeIfAbsent(safeId, id -> new UserProfile(id, false));
    }

    public UserProfile recordSelection(String userId, Integer termId, Integer productId, String parameterCategory, Integer selectedParameterValueInr) {
        UserProfile profile = getOrCreateProfile(userId);
        Instant now = clock.instant();

        int resolvedTermId = termId != null ? termId : 0;
        int resolvedProductId = productId != null ? productId : 0;

        if (resolvedTermId > 0 && resolvedProductId == 0) {
            SearchTerm term = dataStore.getTerm(resolvedTermId);
            if (term != null) {
                resolvedProductId = term.productId();
            }
        }

        if (resolvedProductId > 0) {
            Product product = dataStore.getProduct(resolvedProductId);
            if (product != null) {
                profile.recordProductSelection(resolvedTermId, product.id(), product.category(), product.brand());
            }
        }

        if (parameterCategory != null && selectedParameterValueInr != null && selectedParameterValueInr > 0) {
            profile.recordParameterSelection(parameterCategory, selectedParameterValueInr, now);
        }

        return profile;
    }

    public void recordTypedParameter(String userId, String category, int valueInr) {
        if (category == null || valueInr <= 0) {
            return;
        }
        getOrCreateProfile(userId).recordParameterTyped(category, valueInr, clock.instant());
    }

    /**
     * Computes normalized per-user affinity score in [0.0, 1.0] for a candidate product.
     */
    public double computeUserPreferenceScore(UserProfile profile, Product product) {
        if (profile == null || product == null) {
            return 0.0;
        }
        int prodHits = profile.getProductCount(product.id());
        int brandHits = profile.getBrandCount(product.brand());
        int catHits = profile.getCategoryCount(product.category());

        if (prodHits == 0 && brandHits == 0 && catHits == 0) {
            return 0.0;
        }
        double raw = (prodHits * 0.50) + (brandHits * 0.30) + (catHits * 0.15);
        return Math.min(1.0, raw / 2.0);
    }

    public UserProfileSummary toSummary(String userId) {
        UserProfile profile = getOrCreateProfile(userId);
        List<String> recentTexts = profile.getRecentTermIdsSnapshot().stream()
                .map(dataStore::getTerm)
                .filter(t -> t != null)
                .map(SearchTerm::text)
                .toList();

        return new UserProfileSummary(
                profile.getUserId(),
                profile.getProfileVersion(),
                recentTexts,
                profile.getCategoryCountsSnapshot(),
                profile.getBrandCountsSnapshot(),
                profile.getParameterSelectionCountsSnapshot(),
                profile.isSyntheticSeeded()
        );
    }

    private void seedSelectionsForBrandAndCategory(UserProfile profile, String brand, String category, int count) {
        List<Product> matching = dataStore.getProductsByCategory(category).stream()
                .filter(p -> p.brand().equalsIgnoreCase(brand))
                .limit(count)
                .toList();
        for (Product p : matching) {
            int matchingTermId = dataStore.getDictionary().stream()
                    .filter(t -> t.productId() == p.id())
                    .map(SearchTerm::id)
                    .findFirst()
                    .orElse(0);
            profile.recordProductSelection(matchingTermId, p.id(), p.category(), p.brand());
        }
    }
}
