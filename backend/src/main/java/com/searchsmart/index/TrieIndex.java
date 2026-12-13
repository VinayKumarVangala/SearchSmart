package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;
import com.searchsmart.model.SearchTerm;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * High-performance Compressed Radix (Patricia) Trie backed by direct-indexed child arrays
 * with startup-precomputed bounded Top-M metadata per node.
 *
 * Supports two retrieval contracts:
 * 1. {@link #findExactPrefixCandidates(String)} — full exact-prefix subtree enumeration O(P + S),
 *    preserving 100% mathematical candidate-set equivalence against LinearSearchEngine.
 * 2. {@link #findBoundedTopCandidates(String)} / {@link #collectBoundedFromNode(TrieNode, int)} —
 *    genuine O(P + M) bounded retrieval reading startup-precomputed diverse Top-M candidates
 *    and exact {@code subtreeTermCount} in O(1) without scanning large subtrees.
 */
public final class TrieIndex {

    public static final int PRECOMPUTED_TOP_M = 48;

    public record PrefixRetrievalResult(
            List<Integer> matchedTermIds,
            int totalSubtreeMatches,
            int trieNodesVisited,
            TrieNode prefixNode
    ) {
        public PrefixRetrievalResult(List<Integer> matchedTermIds, int trieNodesVisited, TrieNode prefixNode) {
            this(matchedTermIds, matchedTermIds.size(), trieNodesVisited, prefixNode);
        }
    }

    private final TrieNode root = new TrieNode("");
    private int nodeCount = 1;
    private int internalArrayNodeCount = 0;
    private int indexedTermCount = 0;
    private boolean topKPrecomputed = false;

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
     * Inserts a SearchTerm into the Compressed Radix Trie, splitting compressed edges on demand.
     * Spaces (' ') are indexed as ordinary characters for multi-word phrase support.
     */
    public void insert(SearchTerm term) {
        String normalized = term.normalizedText();
        if (normalized == null || normalized.isEmpty()) {
            return;
        }
        topKPrecomputed = false;
        TrieNode current = root;
        int pos = 0;
        int len = normalized.length();

        while (pos < len) {
            char lead = normalized.charAt(pos);
            TrieNode child = current.getChild(lead);

            if (child == null) {
                if (!current.hasArrayChildren() && TrieNode.charToIndex(lead) >= 0) {
                    internalArrayNodeCount++;
                }
                TrieNode leaf = new TrieNode(normalized.substring(pos));
                leaf.addTermId(term.id());
                current.putChild(lead, leaf);
                nodeCount++;
                indexedTermCount++;
                return;
            }

            String edge = child.getEdgeLabel();
            int edgeLen = edge.length();
            int maxMatch = Math.min(edgeLen, len - pos);
            int lcp = 0;
            while (lcp < maxMatch && edge.charAt(lcp) == normalized.charAt(pos + lcp)) {
                lcp++;
            }

            if (lcp == edgeLen) {
                pos += edgeLen;
                current = child;
                if (pos == len) {
                    if (!current.getTerminalTermIds().contains(term.id())) {
                        current.addTermId(term.id());
                        indexedTermCount++;
                    }
                    return;
                }
            } else {
                // Split compressed edge at lcp
                String commonPrefix = edge.substring(0, lcp);
                String childRemainder = edge.substring(lcp);

                TrieNode splitNode = new TrieNode(commonPrefix);
                child.setEdgeLabel(childRemainder);

                if (TrieNode.charToIndex(childRemainder.charAt(0)) >= 0) {
                    internalArrayNodeCount++;
                }
                splitNode.putChild(childRemainder.charAt(0), child);
                current.putChild(lead, splitNode);
                nodeCount++;

                if (pos + lcp == len) {
                    splitNode.addTermId(term.id());
                    indexedTermCount++;
                } else {
                    String newRemainder = normalized.substring(pos + lcp);
                    TrieNode newLeaf = new TrieNode(newRemainder);
                    newLeaf.addTermId(term.id());
                    splitNode.putChild(newRemainder.charAt(0), newLeaf);
                    nodeCount++;
                    indexedTermCount++;
                }
                return;
            }
        }
    }

    /**
     * Builds the Compressed Radix Trie from the canonical dictionary and precomputes
     * per-node exact subtree counts and diverse Top-M candidate lists once at startup.
     */
    public void buildFromDictionary(List<SearchTerm> dictionary) {
        buildFromDictionary(dictionary, null);
    }

    public void buildFromDictionary(List<SearchTerm> dictionary, Map<Integer, SearchTerm> termById) {
        for (int i = 0; i < dictionary.size(); i++) {
            insert(dictionary.get(i));
        }
        precomputeTopKMetadata(dictionary, termById);
    }

    /**
     * Single post-order pass computing exact {@code subtreeTermCount} and diverse Top-M
     * candidate term IDs (deduplicated across products & preferring shorter high-signal terms)
     * at every node once at startup.
     */
    public void precomputeTopKMetadata(List<SearchTerm> dictionary, Map<Integer, SearchTerm> termById) {
        Map<Integer, SearchTerm> lookup = termById;
        if (lookup == null && dictionary != null && !dictionary.isEmpty()) {
            java.util.HashMap<Integer, SearchTerm> built = new java.util.HashMap<>(dictionary.size() * 2);
            for (SearchTerm t : dictionary) {
                built.put(t.id(), t);
            }
            lookup = built;
        }
        precomputeRecursive(root, lookup);
        topKPrecomputed = true;
    }

    private void precomputeRecursive(TrieNode node, Map<Integer, SearchTerm> termById) {
        List<TrieNode> children = new ArrayList<>(4);
        node.collectDirectChildren(children);

        int totalCount = node.getTerminalTermIds().size();
        List<Integer> pool = new ArrayList<>(PRECOMPUTED_TOP_M * 2);
        pool.addAll(node.getTerminalTermIds());

        for (int i = 0; i < children.size(); i++) {
            TrieNode child = children.get(i);
            precomputeRecursive(child, termById);
            totalCount += child.getSubtreeTermCount();
            int[] childTop = child.getTopTermIds();
            for (int j = 0; j < childTop.length; j++) {
                pool.add(childTop[j]);
            }
        }

        node.setSubtreeTermCount(totalCount);

        if (pool.isEmpty()) {
            node.setTopTermIds(new int[0]);
            return;
        }

        if (pool.size() <= PRECOMPUTED_TOP_M) {
            int[] exact = new int[pool.size()];
            for (int i = 0; i < pool.size(); i++) {
                exact[i] = pool.get(i);
            }
            node.setTopTermIds(exact);
            return;
        }

        // Prioritize curated phrases & aliases alongside shorter high-signal terms, preserving product diversity
        if (termById != null) {
            pool.sort(Comparator
                    .comparingInt((Integer id) -> {
                        SearchTerm t = termById.get(id);
                        if (t == null) return 9;
                        return switch (t.type()) {
                            case PHRASE -> 0;
                            case ALIAS -> 1;
                            case BRAND, CATEGORY -> 2;
                            case PRODUCT -> 3;
                        };
                    })
                    .thenComparingInt(id -> {
                        SearchTerm t = termById.get(id);
                        return t == null ? 999 : t.normalizedText().length();
                    })
                    .thenComparingInt(id -> id));
        } else {
            Collections.sort(pool);
        }

        int[] selected = new int[PRECOMPUTED_TOP_M];
        int count = 0;
        Set<Integer> seenProducts = new HashSet<>(PRECOMPUTED_TOP_M * 2);
        List<Integer> overflow = new ArrayList<>();

        for (int i = 0; i < pool.size() && count < PRECOMPUTED_TOP_M; i++) {
            int tid = pool.get(i);
            SearchTerm t = termById != null ? termById.get(tid) : null;
            if (t == null || seenProducts.add(t.productId())) {
                selected[count++] = tid;
            } else {
                overflow.add(tid);
            }
        }
        for (int i = 0; i < overflow.size() && count < PRECOMPUTED_TOP_M; i++) {
            selected[count++] = overflow.get(i);
        }
        if (count < PRECOMPUTED_TOP_M) {
            int[] trimmed = new int[count];
            System.arraycopy(selected, 0, trimmed, 0, count);
            node.setTopTermIds(trimmed);
        } else {
            node.setTopTermIds(selected);
        }
    }

    /**
     * Full exact-prefix subtree retrieval O(P + S) — returns ALL exact-prefix term IDs sorted ascending.
     * Used by RetrievalEquivalenceTest to guarantee mathematical equivalence with LinearSearchEngine.
     */
    public PrefixRetrievalResult findExactPrefixCandidates(String query) {
        String normalized = TextNormalizer.normalizeQuery(query);
        if (normalized.isEmpty()) {
            return new PrefixRetrievalResult(List.of(), 0, 0, root);
        }
        NodeLookup lookup = locatePrefixNode(normalized);
        if (lookup.node == null) {
            return new PrefixRetrievalResult(List.of(), 0, lookup.visited, null);
        }
        return collectFromNode(lookup.node, lookup.visited);
    }

    /**
     * Genuine O(P + M) bounded Top-K retrieval using precomputed per-node metadata.
     * Visits ONLY the prefix edges (typically 1-6 Radix nodes) regardless of subtree size.
     */
    public PrefixRetrievalResult findBoundedTopCandidates(String query) {
        String normalized = TextNormalizer.normalizeQuery(query);
        if (normalized.isEmpty()) {
            return new PrefixRetrievalResult(List.of(), 0, 0, root);
        }
        NodeLookup lookup = locatePrefixNode(normalized);
        if (lookup.node == null) {
            return new PrefixRetrievalResult(List.of(), 0, lookup.visited, null);
        }
        return collectBoundedFromNode(lookup.node, lookup.visited);
    }

    /**
     * O(M) bounded retrieval starting from a pre-navigated Radix TrieNode (incremental traversal).
     */
    public PrefixRetrievalResult collectBoundedFromNode(TrieNode prefixNode, int initialNodesVisited) {
        if (prefixNode == null) {
            return new PrefixRetrievalResult(List.of(), 0, initialNodesVisited, null);
        }
        if (!topKPrecomputed) {
            return collectFromNode(prefixNode, initialNodesVisited);
        }
        return new PrefixRetrievalResult(
                prefixNode.getTopTermIdList(),
                prefixNode.getSubtreeTermCount(),
                Math.max(1, initialNodesVisited),
                prefixNode
        );
    }

    /**
     * Full subtree DFS collection starting from a given Radix TrieNode (sorted ascending by termId).
     */
    public PrefixRetrievalResult collectFromNode(TrieNode prefixNode, int initialNodesVisited) {
        if (prefixNode == null) {
            return new PrefixRetrievalResult(List.of(), 0, initialNodesVisited, null);
        }
        List<Integer> collected = new ArrayList<>();
        int visited = initialNodesVisited;
        Deque<TrieNode> stack = new ArrayDeque<>();
        List<TrieNode> scratchChildren = new ArrayList<>(8);
        stack.push(prefixNode);

        while (!stack.isEmpty()) {
            TrieNode node = stack.pop();
            visited++;
            if (node.isTerminal()) {
                collected.addAll(node.getTerminalTermIds());
            }
            scratchChildren.clear();
            node.collectDirectChildren(scratchChildren);
            for (int i = 0; i < scratchChildren.size(); i++) {
                stack.push(scratchChildren.get(i));
            }
        }
        Collections.sort(collected);
        return new PrefixRetrievalResult(collected, collected.size(), visited, prefixNode);
    }

    private record NodeLookup(TrieNode node, int visited) {
    }

    private NodeLookup locatePrefixNode(String normalized) {
        TrieNode current = root;
        int pos = 0;
        int len = normalized.length();
        int visited = 0;

        while (pos < len) {
            TrieNode child = current.getChild(normalized.charAt(pos));
            visited++;
            if (child == null) {
                return new NodeLookup(null, visited);
            }
            String edge = child.getEdgeLabel();
            int edgeLen = edge.length();
            int remaining = len - pos;
            int checkLen = Math.min(edgeLen, remaining);
            for (int k = 1; k < checkLen; k++) {
                if (edge.charAt(k) != normalized.charAt(pos + k)) {
                    return new NodeLookup(null, visited);
                }
            }
            pos += checkLen;
            current = child;
        }
        return new NodeLookup(current, visited);
    }

    /**
     * Realistic heap estimate (bytes) reflecting compressed Radix node count,
     * lazy internal 38-slot arrays, and compact Top-M int arrays.
     */
    public long estimateMemoryBytes() {
        long baseNodeBytes = (long) nodeCount * 64L;
        long arrayBytes = (long) internalArrayNodeCount * (16L + (TrieNode.ARRAY_SIZE * 4L));
        long topKBytes = (long) nodeCount * 24L;
        return baseNodeBytes + arrayBytes + topKBytes;
    }
}
