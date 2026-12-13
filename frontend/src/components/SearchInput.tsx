import React, { useMemo } from 'react';
import { Search, X, CornerDownLeft } from 'lucide-react';
import type { SearchCandidate } from '../types/search';

interface SearchInputProps {
  query: string;
  onQueryChange: (next: string) => void;
  suggestions: SearchCandidate[];
  activeIndex: number;
  dropdownOpen: boolean;
  onDropdownOpenChange: (open: boolean) => void;
  onActiveIndexChange: (index: number) => void;
  onSelectCandidate: (candidate: SearchCandidate) => void;
  onSubmitRawQuery: () => void;
  placeholder?: string;
  inputId?: string;
  loading?: boolean;
  debounceMs: number;
}

/**
 * Shared search input with inline ghost completion and full keyboard navigation.
 * Inline ghost completion appears ONLY when the top exact-prefix candidate genuinely
 * starts with the entered text (case-insensitive) so typed text is never corrupted.
 */
export const SearchInput: React.FC<SearchInputProps> = ({
  query,
  onQueryChange,
  suggestions,
  activeIndex,
  dropdownOpen,
  onDropdownOpenChange,
  onActiveIndexChange,
  onSelectCandidate,
  onSubmitRawQuery,
  placeholder = 'Search products, brands, phrases, or try "best laptop under 8"...',
  inputId = 'searchsmart-input',
  loading = false,
  debounceMs,
}) => {
  const inlineCompletion = useMemo(() => {
    if (!query || query.trim().length === 0 || suggestions.length === 0) {
      return null;
    }
    const top = suggestions[0];
    const lowerQuery = query.toLowerCase();
    if (!top.normalizedText.startsWith(lowerQuery)) {
      return null;
    }
    if (top.text.length <= query.length) {
      return null;
    }
    // Preserve the user's exact typed prefix and append only the genuine suffix
    const suffix = top.text.slice(query.length);
    return {
      fullText: query + suffix,
      suffix,
      candidate: top,
    };
  }, [query, suggestions]);

  const handleKeyDown = (event: React.KeyboardEvent<HTMLInputElement>) => {
    if (event.key === 'ArrowDown') {
      if (suggestions.length > 0) {
        event.preventDefault();
        onDropdownOpenChange(true);
        const next = activeIndex < suggestions.length - 1 ? activeIndex + 1 : 0;
        onActiveIndexChange(next);
      }
      return;
    }

    if (event.key === 'ArrowUp') {
      if (suggestions.length > 0) {
        event.preventDefault();
        onDropdownOpenChange(true);
        const prev = activeIndex > 0 ? activeIndex - 1 : suggestions.length - 1;
        onActiveIndexChange(prev);
      }
      return;
    }

    if (event.key === 'Escape') {
      if (dropdownOpen) {
        event.preventDefault();
        onDropdownOpenChange(false);
        onActiveIndexChange(-1);
      }
      return;
    }

    if (event.key === 'Tab' && inlineCompletion) {
      event.preventDefault();
      onQueryChange(inlineCompletion.fullText);
      onActiveIndexChange(-1);
      return;
    }

    if (event.key === 'ArrowRight' && inlineCompletion) {
      const target = event.currentTarget;
      const atEnd = target.selectionStart === query.length && target.selectionEnd === query.length;
      if (atEnd) {
        event.preventDefault();
        onQueryChange(inlineCompletion.fullText);
        onActiveIndexChange(-1);
      }
      return;
    }

    if (event.key === 'Enter') {
      event.preventDefault();
      if (dropdownOpen && activeIndex >= 0 && activeIndex < suggestions.length) {
        onSelectCandidate(suggestions[activeIndex]);
      } else {
        onSubmitRawQuery();
      }
    }
  };

  return (
    <div className="search-input-wrapper">
      <div className="search-input-box">
        <Search className="search-icon" size={18} aria-hidden="true" />
        <div className="search-input-layer">
          {inlineCompletion && (
            <div className="inline-ghost" aria-hidden="true" data-testid="inline-ghost">
              <span className="ghost-typed">{query}</span>
              <span className="ghost-suffix">{inlineCompletion.suffix}</span>
            </div>
          )}
          <input
            id={inputId}
            type="text"
            role="combobox"
            aria-label="Search products"
            aria-autocomplete="both"
            aria-expanded={dropdownOpen && suggestions.length > 0}
            aria-controls={`${inputId}-listbox`}
            aria-activedescendant={
              activeIndex >= 0 ? `${inputId}-option-${activeIndex}` : undefined
            }
            className="search-text-input"
            value={query}
            placeholder={placeholder}
            onChange={(e) => {
              onQueryChange(e.target.value);
              onDropdownOpenChange(true);
              onActiveIndexChange(-1);
            }}
            onFocus={() => onDropdownOpenChange(true)}
            onKeyDown={handleKeyDown}
            autoComplete="off"
            spellCheck={false}
          />
        </div>
        <div className="search-input-actions">
          {loading && <span className="loading-pill">Searching…</span>}
          {inlineCompletion && (
            <span className="kbd-hint" title="Press Tab or Right Arrow to accept inline completion">
              Tab ⇥
            </span>
          )}
          {query.length > 0 && (
            <button
              type="button"
              className="icon-btn"
              aria-label="Clear search"
              onClick={() => {
                onQueryChange('');
                onActiveIndexChange(-1);
              }}
            >
              <X size={16} />
            </button>
          )}
          <button
            type="button"
            className="submit-btn"
            aria-label="Submit search"
            onClick={onSubmitRawQuery}
          >
            <CornerDownLeft size={15} />
          </button>
        </div>
      </div>
      <div className="search-input-meta">
        <span>
          Keyboard: ↑/↓ navigate · Enter select · Tab/→ accept inline completion · Esc close
        </span>
        <span className="debounce-tag" title="UI request-volume optimisation (not an algorithm speedup)">
          UI Debounce: {debounceMs} ms
        </span>
      </div>
    </div>
  );
};
