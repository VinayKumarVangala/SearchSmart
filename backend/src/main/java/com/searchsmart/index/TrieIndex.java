package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;
import com.searchsmart.model.SearchTerm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Character-level prefix Trie supporting single words, brands, categories,
 * aliases, and multi-word phrases where spaces (' ') are ordinary indexed characters.
 *
 * Built once at startup and read concurrently without locks.
 */
public final class TrieIndex {

    public record PrefixRetrievalResult(
            List<Integer> matchedTermIds,
            int trieNodesVisited,
            TrieNode prefixNode
    ) {
    }

    private final TrieNode root = new TrieNode();
    private int nodeCount = 1;
    private int indexedTermCount = 0;

    public TrieNode getRoot() {
        return root;
    }

    public int getNodeCount() {
        return nodeCount;
    }

    public int getIndexedTermCount() {
        return indexedTermCount;
    }

    /**
     * Inserts a SearchTerm using its normalized text. Spaces are preserved as ordinary characters.
     */
    public void insert(SearchTerm term) {
        String normalized = term.normalizedText();
        if (normalized == null || normalized.isEmpty()) {
            return;
        }
        TrieNode current = root;
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            TrieNode next = current.getChild(ch);
            if (next == null) {
                next = current.getOrCreateChild(ch);
                nodeCount++;
            }
            current = next;
        }
        if (!current.getTerminalTermIds().contains(term.id())) {
            current.addTermId(term.id());
            indexedTermCount++;
        }
    }

    /**
     * Inserts all terms from the canonical shared dictionary once at startup.
     */
    public void buildFromDictionary(List<SearchTerm> dictionary) {
        for (SearchTerm term : dictionary) {
            insert(term);
        }
    }

    /**
     * Retrieves all exact-prefix candidate term IDs from the Trie root for the given raw or normalized query.
     * Returned term IDs are sorted ascending (which matches canonical dictionary order).
     */
    public PrefixRetrievalResult findExactPrefixCandidates(String query) {
        String normalized = TextNormalizer.normalizeQuery(query);
        if (normalized.isEmpty()) {
            return new PrefixRetrievalResult(List.of(), 0, root);
        }
        int visited = 0;
        TrieNode current = root;
        for (int i = 0; i < normalized.length(); i++) {
            current = current.getChild(normalized.charAt(i));
            visited++;
            if (current == null) {
                return new PrefixRetrievalResult(List.of(), visited, null);
            }
        }
        return collectFromNode(current, visited);
    }

    /**
     * Collects all exact-prefix candidate term IDs starting from a pre-navigated TrieNode
     * (used by IncrementalTrieNavigator to avoid re-traversing the already matched prefix).
     */
    public PrefixRetrievalResult collectFromNode(TrieNode prefixNode, int initialNodesVisited) {
        if (prefixNode == null) {
            return new PrefixRetrievalResult(List.of(), initialNodesVisited, null);
        }
        List<Integer> collected = new ArrayList<>();
        int visited = initialNodesVisited;
        Deque<TrieNode> stack = new ArrayDeque<>();
        stack.push(prefixNode);

        while (!stack.isEmpty()) {
            TrieNode node = stack.pop();
            visited++;
            if (node.isTerminal()) {
                collected.addAll(node.getTerminalTermIds());
            }
            for (TrieNode child : node.getChildrenView().values()) {
                stack.push(child);
            }
        }
        Collections.sort(collected);
        return new PrefixRetrievalResult(collected, visited, prefixNode);
    }

    /**
     * Rough heap memory estimate (bytes) for reporting in CatalogSummary and benchmarks.
     * Based on typical 64-bit JVM compressed-oops object & HashMap node overheads.
     */
    public long estimateMemoryBytes() {
        long perNodeBytes = 96L;
        long perTermRefBytes = 24L;
        return (nodeCount * perNodeBytes) + (indexedTermCount * perTermRefBytes);
    }
}
