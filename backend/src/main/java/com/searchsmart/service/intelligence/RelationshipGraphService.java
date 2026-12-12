package com.searchsmart.service.intelligence;

import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.SuggestionSource;
import com.searchsmart.model.TermType;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * In-memory weighted product relationship graph built ONCE at startup from SearchDataStore.
 *
 * Uses adjacency lists {@code Map<Integer, List<WeightedEdge>>}:
 * - Enriches ranking context ONLY for candidates that already satisfied exact-prefix matching.
 * - Produces strictly separated related-product suggestions so unrelated items never leak
 *   into the exact-prefix suggestion list.
 */
@Service
public class RelationshipGraphService {

    private static final Map<String, List<String>> COMPLEMENTARY_CATEGORIES = Map.of(
            "Laptops", List.of("Accessories", "Audio"),
            "Smartphones", List.of("Audio", "Wearables", "Accessories"),
            "Audio", List.of("Smartphones", "Laptops", "Wearables"),
            "Hair Care", List.of("Skin Care"),
            "Skin Care", List.of("Hair Care"),
            "Home Appliances", List.of("Accessories"),
            "Wearables", List.of("Smartphones", "Audio"),
            "Accessories", List.of("Laptops", "Smartphones")
    );

    private final SearchDataStore dataStore;
    private Map<Integer, List<WeightedEdge>> adjacencyList = Map.of();

    public RelationshipGraphService(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    @PostConstruct
    public void buildGraphOnce() {
        List<Product> products = dataStore.getProducts();
        if (products.isEmpty()) {
            return;
        }
        Map<String, List<Product>> byBrand = new HashMap<>();
        Map<String, List<Product>> byCategory = new HashMap<>();
        for (Product p : products) {
            byBrand.computeIfAbsent(p.brand(), k -> new ArrayList<>()).add(p);
            byCategory.computeIfAbsent(p.category(), k -> new ArrayList<>()).add(p);
        }

        Map<Integer, List<WeightedEdge>> built = new HashMap<>(products.size() * 2);

        for (Product p : products) {
            List<WeightedEdge> edges = new ArrayList<>(8);
            Set<Integer> connected = new HashSet<>();
            connected.add(p.id());

            // 1. Complementary category products (highest cross-sell relevance, weight 0.85)
            List<String> compCategories = COMPLEMENTARY_CATEGORIES.getOrDefault(p.category(), List.of());
            for (String compCat : compCategories) {
                List<Product> candidates = byCategory.getOrDefault(compCat, List.of());
                if (!candidates.isEmpty()) {
                    Product target = candidates.get(p.id() % candidates.size());
                    if (connected.add(target.id())) {
                        edges.add(new WeightedEdge(target.id(), 0.85, "COMPLEMENTARY_ACCESSORY"));
                    }
                }
            }

            // 2. Same-brand ecosystem products (weight 0.72)
            List<Product> brandPeers = byBrand.getOrDefault(p.brand(), List.of());
            int brandAdded = 0;
            for (int offset = 1; offset <= brandPeers.size() && brandAdded < 2; offset++) {
                Product peer = brandPeers.get((p.id() + offset) % brandPeers.size());
                if (connected.add(peer.id())) {
                    edges.add(new WeightedEdge(peer.id(), 0.72, "SAME_BRAND_ECOSYSTEM"));
                    brandAdded++;
                }
            }

            // 3. Similar category peers in nearby price bracket (weight 0.55)
            List<Product> catPeers = byCategory.getOrDefault(p.category(), List.of());
            int catAdded = 0;
            for (int offset = 1; offset <= catPeers.size() && catAdded < 2; offset++) {
                Product peer = catPeers.get((p.id() * 3 + offset) % catPeers.size());
                if (connected.add(peer.id())) {
                    edges.add(new WeightedEdge(peer.id(), 0.55, "SIMILAR_CATEGORY"));
                    catAdded++;
                }
            }

            edges.sort(Comparator.comparingDouble(WeightedEdge::weight).reversed());
            built.put(p.id(), List.copyOf(edges));
        }

        this.adjacencyList = Collections.unmodifiableMap(built);
    }

    public List<WeightedEdge> getNeighbors(int productId) {
        return adjacencyList.getOrDefault(productId, List.of());
    }

    public int getNodeCount() {
        return adjacencyList.size();
    }

    /**
     * Computes contextual graph affinity in [0.0, 1.0] for an exact-prefix candidate product
     * relative to the user's recently interacted products (plus structural graph centrality).
     */
    public double computeGraphContextScore(int candidateProductId, UserProfile profile) {
        List<WeightedEdge> neighbors = getNeighbors(candidateProductId);
        if (neighbors.isEmpty()) {
            return 0.0;
        }
        double maxConnection = 0.0;
        if (profile != null) {
            Set<Integer> userProductIds = new HashSet<>(profile.getPreferredProductIds());
            for (WeightedEdge edge : neighbors) {
                if (userProductIds.contains(edge.targetProductId())) {
                    maxConnection = Math.max(maxConnection, edge.weight());
                }
            }
            // Check incoming links from user's interacted products
            for (int userProdId : userProductIds) {
                for (WeightedEdge edge : getNeighbors(userProdId)) {
                    if (edge.targetProductId() == candidateProductId) {
                        maxConnection = Math.max(maxConnection, edge.weight());
                    }
                }
            }
        }
        // Baseline structural connectivity bonus (modest, capped at 0.30) when user has no prior history
        double structuralBase = Math.min(0.30, neighbors.size() * 0.05);
        return Math.min(1.0, Math.max(maxConnection, structuralBase));
    }

    /**
     * Returns strictly separated related products derived from the top exact-prefix matches.
     * Excludes products already present in exactSuggestions so the UI shows genuinely complementary items.
     */
    public List<SearchCandidate> findRelatedProducts(List<SearchCandidate> exactSuggestions, int maxRelated) {
        if (exactSuggestions.isEmpty() || maxRelated <= 0) {
            return List.of();
        }
        Set<Integer> exactProductIds = new HashSet<>();
        for (SearchCandidate c : exactSuggestions) {
            exactProductIds.add(c.productId());
        }

        Map<Integer, WeightedEdge> bestEdgeByTarget = new LinkedHashMap<>();
        int seedsToInspect = Math.min(3, exactSuggestions.size());
        for (int i = 0; i < seedsToInspect; i++) {
            SearchCandidate seed = exactSuggestions.get(i);
            for (WeightedEdge edge : getNeighbors(seed.productId())) {
                if (exactProductIds.contains(edge.targetProductId())) {
                    continue;
                }
                bestEdgeByTarget.merge(
                        edge.targetProductId(),
                        edge,
                        (a, b) -> a.weight() >= b.weight() ? a : b
                );
            }
        }

        return bestEdgeByTarget.values().stream()
                .sorted(Comparator.comparingDouble(WeightedEdge::weight).reversed())
                .limit(maxRelated)
                .map(edge -> {
                    Product target = dataStore.getProduct(edge.targetProductId());
                    if (target == null) {
                        return null;
                    }
                    int canonicalTermId = dataStore.getDictionary().stream()
                            .filter(t -> t.productId() == target.id() && t.type() == TermType.PRODUCT)
                            .map(SearchTerm::id)
                            .findFirst()
                            .orElse(0);
                    return new SearchCandidate(
                            canonicalTermId,
                            target.name(),
                            target.name().toLowerCase(),
                            target.id(),
                            target.name(),
                            target.brand(),
                            target.category(),
                            target.priceInr(),
                            TermType.PRODUCT,
                            SuggestionSource.RELATED_PRODUCT,
                            round3(edge.weight()),
                            null,
                            "Related via product graph (" + edge.relationType().toLowerCase().replace('_', ' ') + ")",
                            null
                    );
                })
                .filter(c -> c != null)
                .toList();
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
