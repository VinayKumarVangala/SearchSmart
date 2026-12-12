package com.searchsmart.index;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Character-level Trie node storing transitions (including space ' ' for multi-word phrases)
 * and canonical SearchTerm IDs terminating at this node.
 * Built once at startup and treated as effectively immutable during concurrent searches.
 */
public final class TrieNode {

    private final Map<Character, TrieNode> children = new HashMap<>(4);
    private List<Integer> terminalTermIds;

    TrieNode getChild(char ch) {
        return children.get(ch);
    }

    TrieNode getOrCreateChild(char ch) {
        return children.computeIfAbsent(ch, ignored -> new TrieNode());
    }

    void addTermId(int termId) {
        if (terminalTermIds == null) {
            terminalTermIds = new ArrayList<>(2);
        }
        if (!terminalTermIds.contains(termId)) {
            terminalTermIds.add(termId);
        }
    }

    public Map<Character, TrieNode> getChildrenView() {
        return Collections.unmodifiableMap(children);
    }

    public List<Integer> getTerminalTermIds() {
        return terminalTermIds == null ? List.of() : Collections.unmodifiableList(terminalTermIds);
    }

    public boolean isTerminal() {
        return terminalTermIds != null && !terminalTermIds.isEmpty();
    }

    int childCount() {
        return children.size();
    }
}
