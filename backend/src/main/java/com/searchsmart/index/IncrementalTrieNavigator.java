package com.searchsmart.index;

import com.searchsmart.data.TextNormalizer;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stateful incremental Trie traversal (Feature 14).
 *
 * - As the user types additional characters (append), traversal continues from the
 *   current TrieNode rather than restarting from root.
 * - As the user presses Backspace (prefix shrink), nodes are popped from the traversal
 *   node stack in O(deleted chars).
 * - If text is pasted, replaced, or edited in the middle, traversal resets cleanly to root.
 * - Bounded LRU session eviction prevents unbounded memory growth.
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

    private static final class SessionState {
        String currentQuery = "";
        final Deque<TrieNode> validNodeStack = new ArrayDeque<>();
        int deadEndDepth = 0;

        SessionState(TrieNode root) {
            validNodeStack.push(root);
        }

        void reset(TrieNode root) {
            currentQuery = "";
            validNodeStack.clear();
            validNodeStack.push(root);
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

    /**
     * Navigates to the TrieNode for the given query using the session's node stack.
     */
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
            TrieNode current = state.deadEndDepth > 0 ? null : state.validNodeStack.peek();
            return new NavigationResult(current, 0, normalized.length(), true, TraversalMode.REUSED_EXACT);
        }

        // Case 2: User appended characters to the previous query
        if (!previous.isEmpty() && normalized.startsWith(previous)) {
            int steps = 0;
            for (int i = previous.length(); i < normalized.length(); i++) {
                steps++;
                if (state.deadEndDepth > 0) {
                    state.deadEndDepth++;
                } else {
                    TrieNode next = state.validNodeStack.peek().getChild(normalized.charAt(i));
                    if (next == null) {
                        state.deadEndDepth = 1;
                    } else {
                        state.validNodeStack.push(next);
                    }
                }
            }
            state.currentQuery = normalized;
            TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validNodeStack.peek();
            return new NavigationResult(resultNode, steps, previous.length(), true, TraversalMode.APPENDED);
        }

        // Case 3: User backspaced from the previous query
        if (!previous.isEmpty() && previous.startsWith(normalized)) {
            int charsRemoved = previous.length() - normalized.length();
            for (int i = 0; i < charsRemoved; i++) {
                if (state.deadEndDepth > 0) {
                    state.deadEndDepth--;
                } else if (state.validNodeStack.size() > 1) {
                    state.validNodeStack.pop();
                }
            }
            state.currentQuery = normalized;
            TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validNodeStack.peek();
            return new NavigationResult(resultNode, charsRemoved, normalized.length(), true, TraversalMode.BACKSPACED);
        }

        // Case 4: Pasted, replaced, or non-prefix edit -> reset cleanly to root
        state.reset(trieIndex.getRoot());
        int steps = 0;
        for (int i = 0; i < normalized.length(); i++) {
            steps++;
            if (state.deadEndDepth > 0) {
                state.deadEndDepth++;
            } else {
                TrieNode next = state.validNodeStack.peek().getChild(normalized.charAt(i));
                if (next == null) {
                    state.deadEndDepth = 1;
                } else {
                    state.validNodeStack.push(next);
                }
            }
        }
        state.currentQuery = normalized;
        TrieNode resultNode = state.deadEndDepth > 0 ? null : state.validNodeStack.peek();
        return new NavigationResult(resultNode, steps, 0, false, TraversalMode.RESET_ROOT);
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
        TrieNode current = trieIndex.getRoot();
        int steps = 0;
        for (int i = 0; i < normalized.length(); i++) {
            steps++;
            current = current.getChild(normalized.charAt(i));
            if (current == null) {
                return new NavigationResult(null, steps, 0, false, TraversalMode.RESET_ROOT);
            }
        }
        return new NavigationResult(current, steps, 0, false, TraversalMode.RESET_ROOT);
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
