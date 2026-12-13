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
 * Uses adjacency lists {@code Map<Integer, List<WeightedEdge>>} plus a precomputed
 * O(1) {@code canonicalTermIdByProductId} map so neither ranking nor related-product
 * lookup ever scans the dictionary during a query.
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
    private Map<Integer, List<WeightedEdge>> reverseAdjacencyList = Map.of();
    private Map<Integer, Integer> canonicalTermIdByProductId = Map.of();

    public RelationshipGraphService(SearchDataStore dataStore) {
        this.dataStore = dataStore;
    }

    @PostConstruct
    public void buildGraphOnce() {
        List<Product> products = dataStore.getProducts();
        if (products.isEmpty()) {
            return;
        }

        // Precompute O(1) productId -> canonical PRODUCT SearchTerm id map once at startup
        Map<Integer, Integer> termMap = new HashMap<>(products.size() * 2);
        for (SearchTerm t : dataStore.getDictionary()) {
            if (t.type() == TermType.PRODUCT) {
                termMap.putIfAbsent(t.productId(), t.id());
            }
        }
        this.canonicalTermIdByProductId = Collections.unmodifiableMap(termMap);

        Map<String, List<Product>> byBrand = new HashMap<>();
        Map<String, List<Product>> byCategory = new HashMap<>();
        for (Product p : products) {
            byBrand.computeIfAbsent(p.brand(), k -> new ArrayList<>()).add(p);
            byCategory.computeIfAbsent(p.category(), k -> new ArrayList<>()).add(p);
        }

        Map<Integer, List<WeightedEdge>> built = new HashMap<>(products.size() * 2);
        Map<Integer, List<WeightedEdge>> reverseBuilt = new HashMap<>(products.size() * 2);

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

            // 3. Similar category peers (weight 0.55)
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
            List<WeightedEdge> immutableEdges = List.copyOf(edges);
            built.put(p.id(), immutableEdges);

            for (WeightedEdge e : immutableEdges) {
                reverseBuilt.computeIfAbsent(e.targetProductId(), k -> new ArrayList<>())
                        .add(new WeightedEdge(p.id(), e.weight(), e.relationType()));
            }
        }

        this.adjacencyList = Collections.unmodifiableMap(built);
        Map<Integer, List<WeightedEdge>> immutableReverse = new HashMap<>(reverseBuilt.size() * 2);
        reverseBuilt.forEach((k, v) -> immutableReverse.put(k, List.copyOf(v)));
        this.reverseAdjacencyList = Collections.unmodifiableMap(immutableReverse);
    }

    public List<WeightedEdge> getNeighbors(int productId) {
        return adjacencyList.getOrDefault(productId, List.of());
    }

    public int getNodeCount() {
        return adjacencyList.size();
    }

    /**
     * Precomputes a per-query map of 1-hop graph affinity scores for all products connected
     * to the user's preferred products, turning per-candidate scoring into a single O(1) lookup.
     */
    public Map<Integer, Double> precomputeUserGraphAffinities(UserProfile profile) {
        if (profile == null) {
            return Map.of();
        }
        List<Integer> userProductIds = profile.getPreferredProductIds();
        if (userProductIds.isEmpty()) {
            return Map.of();
        }
        Map<Integer, Double> affinityByProductId = new HashMap<>(userProductIds.size() * 8);
        for (int userProdId : userProductIds) {
            for (WeightedEdge out : getNeighbors(userProdId)) {
                affinityByProductId.merge(out.targetProductId(), out.weight(), Math::max);
            }
            for (WeightedEdge in : reverseAdjacencyList.getOrDefault(userProdId, List.of())) {
                affinityByProductId.merge(in.targetProductId(), in.weight(), Math::max);
            }
        }
        return affinityByProductId;
    }

    /**
     * O(1) graph context lookup using precomputed per-query user affinities.
     */
    public double getFastGraphContextScore(int candidateProductId, Map<Integer, Double> precomputedUserAffinities) {
        List<WeightedEdge> neighbors = getNeighbors(candidateProductId);
        if (neighbors.isEmpty()) {
            return 0.0;
        }
        double userLink = precomputedUserAffinities.getOrDefault(candidateProductId, 0.0);
        double structuralBase = Math.min(0.30, neighbors.size() * 0.05);
        return Math.min(1.0, Math.max(userLink, structuralBase));
    }

    /**
     * Convenience single-candidate helper (retained for direct unit tests).
     */
    public double computeGraphContextScore(int candidateProductId, UserProfile profile) {
        return getFastGraphContextScore(candidateProductId, precomputeUserGraphAffinities(profile));
    }

    /**
     * Returns strictly separated related products derived from the top exact-prefix matches
     * in O(1) per neighbor using precomputed canonicalTermIdByProductId.
     */
    public List<SearchCandidate> findRelatedProducts(List<SearchCandidate> exactSuggestions, int maxRelated) {
        if (exactSuggestions.isEmpty() || maxRelated <= 0) {
            return List.of();
        }
        Set<Integer> exactProductIds = new HashSet<>(exactSuggestions.size() * 2);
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

        List<WeightedEdge> sortedEdges = new ArrayList<>(bestEdgeByTarget.values());
        sortedEdges.sort(Comparator.comparingDouble(WeightedEdge::weight).reversed());

        int count = Math.min(maxRelated, sortedEdges.size());
        List<SearchCandidate> related = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            WeightedEdge edge = sortedEdges.get(i);
            Product target = dataStore.getProduct(edge.targetProductId());
            if (target == null) {
                continue;
            }
            int canonicalTermId = canonicalTermIdByProductId.getOrDefault(target.id(), 0);
            related.add(new SearchCandidate(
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
            ));
        }
        return List.copyOf(related);
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
