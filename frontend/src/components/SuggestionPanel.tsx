import React from 'react';
import { Sparkles, ListOrdered, Link2, AlertCircle, Sliders, CheckCircle2, Info } from 'lucide-react';
import type { ParameterSuggestion, SearchCandidate, SearchResponse } from '../types/search';

interface SuggestionPanelProps {
  response: SearchResponse | null;
  engineLabel: string;
  isSmart: boolean;
  query: string;
  activeIndex?: number;
  listboxId: string;
  onSelectCandidate: (candidate: SearchCandidate) => void;
  onSelectParameter: (param: ParameterSuggestion, category: string) => void;
  onApplyTypoQuery: (correctedText: string) => void;
  dropdownOpen?: boolean;
}

/**
 * Renders clearly structured recommendation lists:
 * - Main recommendations (Exact-prefix matches, or auto-corrected typo/space matches directly inline for Smart)
 * - Structured budget completions (strict numeric-prefix vs flexible alternatives with verified inventory)
 * - Related products from the product relationship graph
 */
export const SuggestionPanel: React.FC<SuggestionPanelProps> = ({
  response,
  engineLabel,
  isSmart,
  query,
  activeIndex = -1,
  listboxId,
  onSelectCandidate,
  onSelectParameter,
  onApplyTypoQuery,
  dropdownOpen = true,
}) => {
  if (!query.trim()) {
    return (
      <div className="empty-state">
        <p className="empty-title">Start typing to compare Naive Linear vs Optimised Smart Search</p>
        <p className="empty-sub">
          Try multi-brand items (<code>milk</code>, <code>fridge</code>), phrases (<code>wireless h</code>),
          typos or spaces (<code>SAM SNG</code>, <code>M I     C S R</code>), or budgets (<code>best laptop under 8</code>).
        </p>
      </div>
    );
  }

  if (!response) {
    return (
      <div className="empty-state">
        <p className="empty-sub">Searching with {engineLabel}…</p>
      </div>
    );
  }

  const hasExact = response.suggestions.length > 0;
  const isInlineTypoResult =
    isSmart && hasExact && response.suggestions.every((s) => s.source === 'TYPO_CORRECTION');

  // Show a separate "Did you mean?" box ONLY if there are extra typo items not already in the main list
  const mainIds = new Set(response.suggestions.map((s) => s.termId));
  const extraTypos = response.typoSuggestions.filter((t) => !mainIds.has(t.termId));

  const hasStrictParams = response.parameterSuggestions.length > 0;
  const hasFlexParams = response.flexibleParameterSuggestions.length > 0;
  const hasRelated = response.relatedSuggestions.length > 0;

  return (
    <div className="suggestion-panel" data-testid={`results-${response.engine.toLowerCase()}`}>
      <div className={`engine-note ${isSmart ? 'note-smart' : 'note-linear'}`}>
        {isSmart ? <Sparkles size={14} /> : <ListOrdered size={14} />}
        <span>{response.rankingNote}</span>
      </div>

      {/* Section 1: Main Recommendations (aligned side-by-side with Naive Linear!) */}
      {dropdownOpen && (
        <section className="result-section" aria-label="Recommendations">
          <div className="section-header">
            <h4>
              {isInlineTypoResult
                ? `Auto-Corrected Recommendations (${response.suggestions.length} shown)`
                : `Recommendations (${response.suggestions.length} shown of ${response.metrics.candidateCount.toLocaleString()} matched)`}
            </h4>
            <span
              className={`source-badge ${
                isInlineTypoResult ? 'badge-typo' : isSmart ? 'badge-smart' : 'badge-linear'
              }`}
            >
              {isInlineTypoResult
                ? 'Smart Typo / Space Recovery'
                : isSmart
                  ? 'Radix Trie + Smart Ranked'
                  : 'Linear Alphabetical Order'}
            </span>
          </div>

          {hasExact ? (
            <ul id={listboxId} role="listbox" className="candidate-list">
              {response.suggestions.map((item, index) => {
                const isActive = index === activeIndex;
                return (
                  <li
                    key={`${response.engine}-${item.termId}-${index}`}
                    id={`${listboxId}-option-${index}`}
                    role="option"
                    aria-selected={isActive}
                    className={`candidate-item ${isActive ? 'active' : ''}`}
                    onClick={() => onSelectCandidate(item)}
                  >
                    <div className="candidate-main">
                      <div className="candidate-title-row">
                        <span className="candidate-rank">#{index + 1}</span>
                        <span className="candidate-text">{item.text}</span>
                        <span className="term-type-pill">{item.termType}</span>
                        {item.source === 'TYPO_CORRECTION' && (
                          <span className="corrected-pill">
                            {item.editDistance === 0 ? 'Space Fixed' : `Typo Fixed`}
                          </span>
                        )}
                      </div>
                      <div className="candidate-meta">
                        <span>{item.brand}</span>
                        <span>·</span>
                        <span>{item.category}</span>
                        <span>·</span>
                        <span className="price-tag">₹{item.priceInr.toLocaleString('en-IN')}</span>
                      </div>
                      <div className="candidate-explanation">
                        <Info size={12} />
                        <span>{item.explanation}</span>
                      </div>
                    </div>
                    {isSmart && item.score > 0 && (
                      <div className="score-box" title="Combined relevance score">
                        <div className="score-total">{item.score.toFixed(2)}</div>
                        <div className="score-label">Score</div>
                      </div>
                    )}
                  </li>
                );
              })}
            </ul>
          ) : (
            <div className="no-exact-box">
              No matching products found for <code>"{response.normalizedQuery}"</code>.
            </div>
          )}
        </section>
      )}

      {/* Section 2: Intent-aware Dynamic Budget Suggestions (below Recommendations) */}
      {isSmart && response.detectedIntent && (hasStrictParams || hasFlexParams) && (
        <section className="result-section param-section" aria-label="Dynamic Budget Completions">
          <div className="section-header">
            <Sliders size={14} />
            <h4>
              Smart Budget Suggestions: {response.detectedIntent.category} ·{' '}
              {response.detectedIntent.operator} "{response.detectedIntent.numericPrefix}"
            </h4>
          </div>

          {hasStrictParams && (
            <div className="param-group" data-testid="strict-param-group">
              <div className="param-group-label">Matching Budget Options</div>
              <div className="param-chips">
                {response.parameterSuggestions.map((p) => (
                  <button
                    key={`strict-${p.numericValueInr}`}
                    type="button"
                    className="param-chip param-chip-strict"
                    onClick={() => onSelectParameter(p, response.detectedIntent!.category)}
                    title={p.reason}
                  >
                    <span className="param-chip-main">{p.completedQuery}</span>
                    <span className="param-chip-sub">
                      {p.displayValue} ·{' '}
                      {p.inventoryConfirmed ? (
                        <span className="inv-ok">
                          <CheckCircle2 size={11} /> {p.matchingProductCount} in stock
                        </span>
                      ) : (
                        <span className="inv-none">No catalogue items</span>
                      )}
                    </span>
                  </button>
                ))}
              </div>
            </div>
          )}

          {hasFlexParams && (
            <div className="param-group" data-testid="flexible-param-group">
              <div className="param-group-label">Nearby Budget Alternatives</div>
              <div className="param-chips">
                {response.flexibleParameterSuggestions.map((p) => (
                  <button
                    key={`flex-${p.numericValueInr}`}
                    type="button"
                    className="param-chip param-chip-flex"
                    onClick={() => onSelectParameter(p, response.detectedIntent!.category)}
                    title={p.reason}
                  >
                    <span className="param-chip-main">{p.completedQuery}</span>
                    <span className="param-chip-sub">
                      {p.displayValue} · {p.matchingProductCount} items
                    </span>
                  </button>
                ))}
              </div>
            </div>
          )}
        </section>
      )}

      {/* Extra typo suggestions (only shown if distinct from main recommendations) */}
      {isSmart && extraTypos.length > 0 && (
        <section className="result-section typo-section" data-testid="typo-section">
          <div className="section-header">
            <AlertCircle size={14} />
            <h4>Did you mean?</h4>
          </div>
          <div className="typo-list">
            {extraTypos.map((t) => (
              <button
                key={`typo-${t.termId}`}
                type="button"
                className="typo-chip"
                onClick={() => onApplyTypoQuery(t.text)}
              >
                <span>{t.text}</span>
                {t.editDistance !== null && (
                  <span className="edit-dist-badge">dist {t.editDistance}</span>
                )}
              </button>
            ))}
          </div>
        </section>
      )}

      {/* Section 3: Related Products from Weighted Relationship Graph */}
      {isSmart && hasRelated && (
        <section className="result-section related-section" data-testid="related-section">
          <div className="section-header">
            <Link2 size={14} />
            <h4>Related Products (Product Graph)</h4>
          </div>
          <div className="related-grid">
            {response.relatedSuggestions.map((rel) => (
              <button
                key={`rel-${rel.productId}`}
                type="button"
                className="related-card"
                onClick={() => onSelectCandidate(rel)}
              >
                <div className="related-title">{rel.productName}</div>
                <div className="related-meta">
                  {rel.brand} · {rel.category} · ₹{rel.priceInr.toLocaleString('en-IN')}
                </div>
                <div className="related-reason">{rel.explanation}</div>
              </button>
            ))}
          </div>
        </section>
      )}
    </div>
  );
};
