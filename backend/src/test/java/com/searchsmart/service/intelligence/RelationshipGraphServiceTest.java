package com.searchsmart.service.intelligence;

import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.model.Product;
import com.searchsmart.model.SuggestionSource;
import com.searchsmart.model.TermType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RelationshipGraphServiceTest {

    @Test
    void buildsWeightedAdjacencyListsAndSeparatesRelatedProductsFromExactMatches() {
        SearchSmartProperties props = new SearchSmartProperties();
        SearchDataStore dataStore = new SearchDataStore(props);
        dataStore.loadDataset(20260412L, 1000, 16);

        RelationshipGraphService graph = new RelationshipGraphService(dataStore);
        graph.buildGraphOnce();

        assertThat(graph.getNodeCount()).isEqualTo(dataStore.getProducts().size());
        Product laptop = dataStore.getProductsByCategory("Laptops").get(0);
        List<WeightedEdge> edges = graph.getNeighbors(laptop.id());
        assertThat(edges).isNotEmpty();
        assertThat(edges.get(0).weight()).isGreaterThan(0.5);

        SearchCandidate exact = new SearchCandidate(
                1, laptop.name(), laptop.name().toLowerCase(), laptop.id(),
                laptop.name(), laptop.brand(), laptop.category(), laptop.priceInr(),
                TermType.PRODUCT, SuggestionSource.EXACT_PREFIX_SMART, 0.9, null, "exact", null
        );
        List<SearchCandidate> related = graph.findRelatedProducts(List.of(exact), 4);
        assertThat(related).isNotEmpty();
        assertThat(related).allMatch(r -> r.source() == SuggestionSource.RELATED_PRODUCT);
        assertThat(related).noneMatch(r -> r.productId() == laptop.id());
    }
}
