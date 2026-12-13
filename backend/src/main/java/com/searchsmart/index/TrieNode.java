package com.searchsmart.index;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Compressed Radix (Patricia) Trie node backed by a compact direct-indexed array
 * for the hot e-commerce alphabet [a-z, 0-9, ' ', '-'] (38 slots), with a lazy
 * fallback map only for rare punctuation characters.
 *
 * Also stores startup-precomputed {@code subtreeTermCount} and bounded {@code topTermIds}
 * (up to M diverse candidates) enabling genuine O(P + K) autocomplete retrieval without
 * scanning large subtrees on broad 1-2 character prefixes.
 */
public final class TrieNode {

    static final int ARRAY_SIZE = 38; // 0..25: a-z, 26..35: 0-9, 36: ' ', 37: '-'

    private String edgeLabel;
    private TrieNode[] arrayChildren;
    private Map<Character, TrieNode> rareChildren;
    private List<Integer> terminalTermIds;

    // Precomputed once at startup for zero-allocation O(P + K) bounded retrieval
    private int subtreeTermCount;
    private int[] topTermIds = EMPTY_INT_ARRAY;
    private List<Integer> topTermIdList = List.of();

    private static final int[] EMPTY_INT_ARRAY = new int[0];

    TrieNode(String edgeLabel) {
        this.edgeLabel = edgeLabel;
    }

    public String getEdgeLabel() {
        return edgeLabel;
    }

    void setEdgeLabel(String edgeLabel) {
        this.edgeLabel = edgeLabel;
    }

    static int charToIndex(char ch) {
        if (ch >= 'a' && ch <= 'z') {
            return ch - 'a';
        }
        if (ch >= '0' && ch <= '9') {
            return 26 + (ch - '0');
        }
        if (ch == ' ') {
            return 36;
        }
        if (ch == '-') {
            return 37;
        }
        return -1;
    }

    TrieNode getChild(char ch) {
        int idx = charToIndex(ch);
        if (idx >= 0) {
            return arrayChildren == null ? null : arrayChildren[idx];
        }
        return rareChildren == null ? null : rareChildren.get(ch);
    }

    void putChild(char ch, TrieNode child) {
        int idx = charToIndex(ch);
        if (idx >= 0) {
            if (arrayChildren == null) {
                arrayChildren = new TrieNode[ARRAY_SIZE];
            }
            arrayChildren[idx] = child;
        } else {
            if (rareChildren == null) {
                rareChildren = new HashMap<>(2);
            }
            rareChildren.put(ch, child);
        }
    }

    void addTermId(int termId) {
        if (terminalTermIds == null) {
            terminalTermIds = new ArrayList<>(1);
        }
        if (!terminalTermIds.contains(termId)) {
            terminalTermIds.add(termId);
        }
    }

    public List<Integer> getTerminalTermIds() {
        return terminalTermIds == null ? List.of() : Collections.unmodifiableList(terminalTermIds);
    }

    public boolean isTerminal() {
        return terminalTermIds != null && !terminalTermIds.isEmpty();
    }

    public int getSubtreeTermCount() {
        return subtreeTermCount;
    }

    void setSubtreeTermCount(int subtreeTermCount) {
        this.subtreeTermCount = subtreeTermCount;
    }

    public int[] getTopTermIds() {
        return topTermIds;
    }

    public List<Integer> getTopTermIdList() {
        return topTermIdList;
    }

    void setTopTermIds(int[] topTermIds) {
        this.topTermIds = topTermIds;
        if (topTermIds == null || topTermIds.length == 0) {
            this.topTermIdList = List.of();
        } else {
            Integer[] boxed = new Integer[topTermIds.length];
            for (int i = 0; i < topTermIds.length; i++) {
                boxed[i] = topTermIds[i];
            }
            this.topTermIdList = List.of(boxed);
        }
    }

    void collectDirectChildren(List<TrieNode> out) {
        if (arrayChildren != null) {
            for (int i = 0; i < ARRAY_SIZE; i++) {
                TrieNode c = arrayChildren[i];
                if (c != null) {
                    out.add(c);
                }
            }
        }
        if (rareChildren != null) {
            out.addAll(rareChildren.values());
        }
    }

    boolean hasArrayChildren() {
        return arrayChildren != null;
    }
}
