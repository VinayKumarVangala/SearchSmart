package com.searchsmart.data;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.dto.CatalogSummary;
import com.searchsmart.index.IncrementalTrieNavigator;
import com.searchsmart.index.TrieIndex;
import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single application-scoped shared data store injected across all search engines
 * and intelligence services.
 *
 * Guarantees:
 * - Dictionary, lookup maps, and Trie index are built ONCE at startup.
 * - Both LinearSearchEngine and SmartSearchEngine share the exact same canonical dictionary.
 * - Never rebuilt per keystroke or per HTTP request.
 */
@Component
public class SearchDataStore {

    private static final Logger log = LoggerFactory.getLogger(SearchDataStore.class);

    private final SearchSmartProperties properties;

    private List<Product> products = List.of();
    private List<SearchTerm> dictionary = List.of();
    private Map<Integer, Product> productById = Map.of();
    private Map<Integer, SearchTerm> termById = Map.of();
    private Map<String, List<Product>> productsByCategory = Map.of();
    private TrieIndex trieIndex;
    private IncrementalTrieNavigator incrementalTrieNavigator;
    private CatalogSummary catalogSummary;

    public SearchDataStore(SearchSmartProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void initializeOnce() {
        long seed = properties.getDataset().getSeed();
        int targetUniqueTerms = properties.getDataset().getTargetUniqueTerms();
        int maxSessions = properties.getSearch().getMaxIncrementalSessions();
        loadDataset(seed, targetUniqueTerms, maxSessions);
    }

    /**
     * Explicit initialization helper also usable in unit tests without full Spring startup.
     */
    public void loadDataset(long seed, int targetUniqueTerms, int maxSessions) {
        long dictStart = System.nanoTime();
        SyntheticCatalogGenerator.GeneratedDataset dataset =
                SyntheticCatalogGenerator.generate(seed, targetUniqueTerms);
        long dictEnd = System.nanoTime();

        Map<Integer, Product> prodMap = new HashMap<>(dataset.products().size() * 2);
        Map<String, List<Product>> byCategory = new LinkedHashMap<>();
        for (Product product : dataset.products()) {
            prodMap.put(product.id(), product);
            byCategory.computeIfAbsent(product.category().toLowerCase(), k -> new ArrayList<>()).add(product);
        }
        Map<String, List<Product>> immutableByCategory = new LinkedHashMap<>();
        byCategory.forEach((k, v) -> immutableByCategory.put(k, List.copyOf(v)));

        Map<Integer, SearchTerm> tMap = new HashMap<>(dataset.dictionary().size() * 2);
        for (SearchTerm term : dataset.dictionary()) {
            tMap.put(term.id(), term);
        }

        TrieIndex trie = new TrieIndex();
        long trieStart = System.nanoTime();
        trie.buildFromDictionary(dataset.dictionary(), tMap);
        long trieEnd = System.nanoTime();

        this.products = dataset.products();
        this.dictionary = dataset.dictionary();
        this.productById = Collections.unmodifiableMap(prodMap);
        this.termById = Collections.unmodifiableMap(tMap);
        this.productsByCategory = Collections.unmodifiableMap(immutableByCategory);
        this.trieIndex = trie;
        this.incrementalTrieNavigator = new IncrementalTrieNavigator(trie, maxSessions);

        long dictionaryMemoryEstimate = (long) dictionary.size() * 144L + (long) products.size() * 160L;
        long totalEstimatedMemory = dictionaryMemoryEstimate + trie.estimateMemoryBytes();

        this.catalogSummary = new CatalogSummary(
                products.size(),
                dictionary.size(),
                dataset.rawTermsGeneratedBeforeDedupe(),
                dictEnd - dictStart,
                trieEnd - trieStart,
                trie.getNodeCount(),
                totalEstimatedMemory,
                dataset.termCountsByType(),
                dataset.productCountsByCategory(),
                true,
                seed,
                true
        );

        log.info("SearchDataStore initialized once: products={}, uniqueTerms={}, trieNodes={}, dictBuildMs={}, trieBuildMs={}",
                products.size(),
                dictionary.size(),
                trie.getNodeCount(),
                String.format("%.2f", (dictEnd - dictStart) / 1_000_000.0),
                String.format("%.2f", (trieEnd - trieStart) / 1_000_000.0));
    }

    public List<Product> getProducts() {
        return products;
    }

    public List<SearchTerm> getDictionary() {
        return dictionary;
    }

    public Map<Integer, Product> getProductById() {
        return productById;
    }

    public Map<Integer, SearchTerm> getTermById() {
        return termById;
    }

    public Product getProduct(int productId) {
        return productById.get(productId);
    }

    public SearchTerm getTerm(int termId) {
        return termById.get(termId);
    }

    public List<Product> getProductsByCategory(String category) {
        if (category == null) {
            return List.of();
        }
        return productsByCategory.getOrDefault(category.toLowerCase(), List.of());
    }

    public TrieIndex getTrieIndex() {
        return trieIndex;
    }

    public IncrementalTrieNavigator getIncrementalTrieNavigator() {
        return incrementalTrieNavigator;
    }

    public CatalogSummary getCatalogSummary() {
        return catalogSummary;
    }
}
