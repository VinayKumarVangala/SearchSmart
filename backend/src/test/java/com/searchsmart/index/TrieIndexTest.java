package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.TermType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TrieIndexTest {

    private TrieIndex trie;

    @BeforeEach
    void setUp() {
        trie = new TrieIndex();
        List<SearchTerm> terms = List.of(
                term(1, "Wireless Headphones", 10, TermType.PHRASE),
                term(2, "Wireless Headphones Noise Cancelling", 11, TermType.PHRASE),
                term(3, "Wireless Mouse", 12, TermType.PRODUCT),
                term(4, "Apple MacBook Air", 13, TermType.PRODUCT),
                term(5, "Apple iPhone 16", 14, TermType.PRODUCT),
                term(6, "Best Laptop Under 80k", 15, TermType.PHRASE)
        );
        trie.buildFromDictionary(terms);
    }

    @Test
    void handlesExactPrefixHitsAndMultiWordSpaces() {
        TrieIndex.PrefixRetrievalResult res1 = trie.findExactPrefixCandidates("wireless");
        assertThat(res1.matchedTermIds()).containsExactly(1, 2, 3);

        TrieIndex.PrefixRetrievalResult res2 = trie.findExactPrefixCandidates("wireless h");
        assertThat(res2.matchedTermIds()).containsExactly(1, 2);

        TrieIndex.PrefixRetrievalResult res3 = trie.findExactPrefixCandidates("WIRELESS   HEADPHONES");
        assertThat(res3.matchedTermIds()).containsExactly(1, 2);

        TrieIndex.PrefixRetrievalResult res4 = trie.findExactPrefixCandidates("wireless ");
        assertThat(res4.matchedTermIds()).containsExactly(1, 2, 3);
    }

    @Test
    void handlesDuplicateInsertMissAndEmptyInput() {
        int beforeCount = trie.getIndexedTermCount();
        trie.insert(term(1, "Wireless Headphones", 10, TermType.PHRASE));
        assertThat(trie.getIndexedTermCount()).isEqualTo(beforeCount);

        assertThat(trie.findExactPrefixCandidates("nonexistent").matchedTermIds()).isEmpty();
        assertThat(trie.findExactPrefixCandidates("").matchedTermIds()).isEmpty();
        assertThat(trie.findExactPrefixCandidates("   ").matchedTermIds()).isEmpty();
    }

    private static SearchTerm term(int id, String text, int productId, TermType type) {
        return new SearchTerm(id, text, TextNormalizer.normalize(text), productId, type);
    }
}
