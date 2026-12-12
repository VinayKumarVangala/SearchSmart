package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.TermType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IncrementalTrieNavigatorTest {

    private TrieIndex trie;
    private IncrementalTrieNavigator navigator;

    @BeforeEach
    void setUp() {
        trie = new TrieIndex();
        trie.buildFromDictionary(List.of(
                new SearchTerm(1, "wireless headphones", TextNormalizer.normalize("wireless headphones"), 1, TermType.PHRASE),
                new SearchTerm(2, "wireless mouse", TextNormalizer.normalize("wireless mouse"), 2, TermType.PHRASE),
                new SearchTerm(3, "laptop gaming", TextNormalizer.normalize("laptop gaming"), 3, TermType.PHRASE)
        ));
        navigator = new IncrementalTrieNavigator(trie, 16);
    }

    @Test
    void reusesNodeOnAppendPopsStackOnBackspaceAndResetsOnPaste() {
        String session = "sess-1";

        var step1 = navigator.navigate(session, "wir");
        assertThat(step1.mode()).isEqualTo(IncrementalTrieNavigator.TraversalMode.RESET_ROOT);
        assertThat(step1.prefixStepsVisited()).isEqualTo(3);
        assertThat(step1.node()).isNotNull();

        var step2 = navigator.navigate(session, "wirel");
        assertThat(step2.mode()).isEqualTo(IncrementalTrieNavigator.TraversalMode.APPENDED);
        assertThat(step2.incrementalReused()).isTrue();
        assertThat(step2.charsReused()).isEqualTo(3);
        assertThat(step2.prefixStepsVisited()).isEqualTo(2);

        // Append typo into dead end
        var step3 = navigator.navigate(session, "wirelzz");
        assertThat(step3.mode()).isEqualTo(IncrementalTrieNavigator.TraversalMode.APPENDED);
        assertThat(step3.node()).isNull();

        // Backspace out of dead end back to "wirel"
        var step4 = navigator.navigate(session, "wirel");
        assertThat(step4.mode()).isEqualTo(IncrementalTrieNavigator.TraversalMode.BACKSPACED);
        assertThat(step4.node()).isNotNull();
        assertThat(trie.collectFromNode(step4.node(), 0).matchedTermIds()).containsExactly(1, 2);

        // Paste unrelated text -> resets cleanly to root
        var step5 = navigator.navigate(session, "laptop");
        assertThat(step5.mode()).isEqualTo(IncrementalTrieNavigator.TraversalMode.RESET_ROOT);
        assertThat(step5.incrementalReused()).isFalse();
        assertThat(trie.collectFromNode(step5.node(), 0).matchedTermIds()).containsExactly(3);
    }
}
