package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stateful incremental traversal over the Compressed Radix Trie (Feature 14).
 *
 * Tracks a stack of {@code (TrieNode, edgeOffset)} frames so:
 * - Appending characters continues inside the current compressed edge or steps to a child in O(delta).
 * - Pressing Backspace pops frames off the stack (or unwinds dead-end depth) in O(deleted chars).
 * - Pasting/replacing unrelated text resets cleanly to root.
 */
public final class IncrementalTrieNavigator {

    public enum TraversalMode {
        REUSED_EXACT,
        APPENDED,
        BACKSPACED,
        RESET_ROOT
    }

    public record NavigationResult(
            TrieNode node,
            int prefixStepsVisited,
            int charsReused,
            boolean incrementalReused,
            TraversalMode mode
    ) {
    }

    private record StackFrame(TrieNode node, int edgeOffset) {
    }

    private static final class SessionState {
        String currentQuery = "";
        final Deque<StackFrame> validStack = new ArrayDeque<>();
        int deadEndDepth = 0;

        SessionState(TrieNode root) {
            validStack.push(new StackFrame(root, 0));
        }

        void reset(TrieNode root) {
            currentQuery = "";
            validStack.clear();
            validStack.push(new StackFrame(root, 0));
            deadEndDepth = 0;
        }
    }

    private final TrieIndex trieIndex;
    private final int maxSessions;
    private final Map<String, SessionState> sessions;

    public IncrementalTrieNavigator(TrieIndex trieIndex, int maxSessions) {
        this.trieIndex = trieIndex;
        this.maxSessions = Math.max(16, maxSessions);
        this.sessions = new LinkedHashMap<>(64, 0.75f, true);
    }

    public synchronized NavigationResult navigate(String sessionId, String rawQuery) {
        String normalized = TextNormalizer.normalizeQuery(rawQuery);
        if (normalized.isEmpty()) {
            resetSession(sessionId);
            return new NavigationResult(trieIndex.getRoot(), 0, 0, false, TraversalMode.RESET_ROOT);
        }

        if (sessionId == null || sessionId.isBlank()) {
            return traverseFreshFromRoot(normalized);
        }

        SessionState state = sessions.get(sessionId);
        if (state == null) {
            evictIfNeeded();
            state = new SessionState(trieIndex.getRoot());
            sessions.put(sessionId, state);
        }

        String previous = state.currentQuery;

        // Case 1: Identical query repeated
        if (normalized.equals(previous)) {
            TrieNode current = state.deadEndDepth > 0 ? null : state.validStack.peek().node();
            return new NavigationResult(current, 0, normalized.length(), true, TraversalMode.REUSED_EXACT);
        }

        // Case 2: Appended characters
        if (!previous.isEmpty() && normalized.startsWith(previous)) {
            int steps = advanceChars(state, normalized, previous.length(), normalized.length());
            state.currentQuery = normalized;
            TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validStack.peek().node();
            return new NavigationResult(resultNode, steps, previous.length(), true, TraversalMode.APPENDED);
        }

        // Case 3: Backspaced characters
        if (!previous.isEmpty() && previous.startsWith(normalized)) {
            int charsRemoved = previous.length() - normalized.length();
            for (int i = 0; i < charsRemoved; i++) {
                if (state.deadEndDepth > 0) {
                    state.deadEndDepth--;
                } else if (state.validStack.size() > 1) {
                    state.validStack.pop();
                }
            }
            state.currentQuery = normalized;
            TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validStack.peek().node();
            return new NavigationResult(resultNode, charsRemoved, normalized.length(), true, TraversalMode.BACKSPACED);
        }

        // Case 4: Pasted / replaced / non-prefix edit -> reset to root
        state.reset(trieIndex.getRoot());
        int steps = advanceChars(state, normalized, 0, normalized.length());
        state.currentQuery = normalized;
        TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validStack.peek().node();
        return new NavigationResult(resultNode, steps, 0, false, TraversalMode.RESET_ROOT);
    }

    private int advanceChars(SessionState state, String query, int fromIdx, int toIdx) {
        int steps = 0;
        TrieNode root = trieIndex.getRoot();
        for (int i = fromIdx; i < toIdx; i++) {
            steps++;
            if (state.deadEndDepth > 0) {
                state.deadEndDepth++;
                continue;
            }
            char ch = query.charAt(i);
            StackFrame top = state.validStack.peek();
            TrieNode node = top.node();
            String edge = node.getEdgeLabel();
            if (node != root && top.edgeOffset() < edge.length()) {
                if (edge.charAt(top.edgeOffset()) == ch) {
                    state.validStack.push(new StackFrame(node, top.edgeOffset() + 1));
                } else {
                    state.deadEndDepth = 1;
                }
            } else {
                TrieNode next = node.getChild(ch);
                if (next == null) {
                    state.deadEndDepth = 1;
                } else {
                    state.validStack.push(new StackFrame(next, 1));
                }
            }
        }
        return steps;
    }

    public synchronized void resetSession(String sessionId) {
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
    }

    public synchronized int activeSessionCount() {
        return sessions.size();
    }

    private NavigationResult traverseFreshFromRoot(String normalized) {
        SessionState temp = new SessionState(trieIndex.getRoot());
        int steps = advanceChars(temp, normalized, 0, normalized.length());
        TrieNode node = temp.deadEndDepth > 0 ? null : temp.validStack.peek().node();
        return new NavigationResult(node, steps, 0, false, TraversalMode.RESET_ROOT);
    }

    private void evictIfNeeded() {
        if (sessions.size() >= maxSessions) {
            Iterator<String> it = sessions.keySet().iterator();
            if (it.hasNext()) {
                it.next();
                it.remove();
            }
        }
    }
}
