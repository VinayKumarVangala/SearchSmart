import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { vi, describe, it, expect, beforeEach, afterEach } from 'vitest';
import App from '../App';
import { searchApi } from '../services/api';
import type {
  CompareSearchResponse,
  MetricsSnapshot,
  SearchResponse,
  UserProfileSummary,
} from '../types/search';

const mockMetricsSnapshot: MetricsSnapshot = {
  capturedAt: '2026-12-12T10:00:00Z',
  sinceResetAt: '2026-12-12T09:59:00Z',
  catalog: {
    productCount: 890,
    uniqueTermCount: 12000,
    rawTermsGeneratedBeforeDedupe: 18500,
    dictionaryBuildTimeNanos: 85_000_000,
    trieBuildTimeNanos: 22_000_000,
    trieNodeCount: 182241,
    estimatedMemoryBytes: 20_100_000,
    termCountsByType: { PRODUCT: 3000, PHRASE: 8500, BRAND: 80, CATEGORY: 20, ALIAS: 400 },
    productCountsByCategory: { Laptops: 150, Audio: 120 },
    syntheticData: true,
    seed: 20260412,
    ready: true,
  },
  linear: {
    engine: 'LINEAR',
    totalRequests: 4,
    lastLatencyNanos: 820_000,
    averageLatencyNanos: 810_000,
    medianLatencyNanos: 800_000,
    p95LatencyNanos: 900_000,
    averageRetrievalNanos: 780_000,
    throughputRequestsPerSecond: 12.5,
    averageTermsScanned: 12000,
    averageTrieNodesVisited: 0,
    averageCandidateCount: 42,
    cacheHits: 0,
    cacheMisses: 0,
    cacheHitRate: 0,
    averageCacheHitLatencyNanos: 0,
    averageCacheMissLatencyNanos: 0,
    incrementalHits: 0,
    typoFallbacks: 0,
  },
  smart: {
    engine: 'SMART',
    totalRequests: 6,
    lastLatencyNanos: 45_000,
    averageLatencyNanos: 110_000,
    medianLatencyNanos: 85_000,
    p95LatencyNanos: 210_000,
    averageRetrievalNanos: 38_000,
    throughputRequestsPerSecond: 18.2,
    averageTermsScanned: 0,
    averageTrieNodesVisited: 74,
    averageCandidateCount: 42,
    cacheHits: 2,
    cacheMisses: 4,
    cacheHitRate: 0.333,
    averageCacheHitLatencyNanos: 12_000,
    averageCacheMissLatencyNanos: 160_000,
    incrementalHits: 3,
    typoFallbacks: 1,
  },
  cacheCurrentSize: 12,
  cacheMaxSize: 1000,
  topTrendingTerms: ['wireless headphones', 'best laptop under 80k'],
  topPopularTerms: ['wireless headphones', 'apple macbook'],
  syntheticDataNotice: true,
};

const mockProfile: UserProfileSummary = {
  userId: 'demo-laptop-pro',
  profileVersion: 4,
  recentSearches: ['ASUS ZenBook 14'],
  categoryPreferences: { Laptops: 5 },
  brandPreferences: { ASUS: 3, Apple: 2 },
  parameterSelectionCounts: { laptops: { '80000': 2 } },
  syntheticSeeded: true,
};

const mockSmartResponse: SearchResponse = {
  engine: 'SMART',
  query: 'wireless h',
  normalizedQuery: 'wireless h',
  userId: 'demo-laptop-pro',
  suggestions: [
    {
      termId: 101,
      text: 'wireless headphones noise cancelling',
      normalizedText: 'wireless headphones noise cancelling',
      productId: 50,
      productName: 'Sony WH-1000XM5 Wireless ANC',
      brand: 'Sony',
      category: 'Audio',
      priceInr: 29900,
      termType: 'PHRASE',
      source: 'EXACT_PREFIX_SMART',
      score: 0.912,
      scoreBreakdown: {
        prefixRelevance: 0.85,
        graphContext: 0.72,
        userPreference: 0.6,
        globalPopularity: 0.88,
        trendingBoost: 0.5,
        finalScore: 0.912,
      },
      explanation: 'Prefix 0.85 • Graph 0.72 • Popularity 0.88',
      editDistance: null,
    },
  ],
  relatedSuggestions: [
    {
      termId: 205,
      text: 'Logitech MX Master 3S',
      normalizedText: 'logitech mx master 3s',
      productId: 99,
      productName: 'Logitech MX Master 3S',
      brand: 'Logitech',
      category: 'Accessories',
      priceInr: 8995,
      termType: 'PRODUCT',
      source: 'RELATED_PRODUCT',
      score: 0.85,
      scoreBreakdown: null,
      explanation: 'Related via product graph (complementary accessory)',
      editDistance: null,
    },
  ],
  typoSuggestions: [
    {
      termId: 102,
      text: 'wireless headphones',
      normalizedText: 'wireless headphones',
      productId: 51,
      productName: 'Bose QuietComfort',
      brand: 'Bose',
      category: 'Audio',
      priceInr: 24900,
      termType: 'PHRASE',
      source: 'TYPO_CORRECTION',
      score: 0.7,
      scoreBreakdown: null,
      explanation: 'Typo fallback (edit distance 1)',
      editDistance: 1,
    },
  ],
  parameterSuggestions: [
    {
      completedQuery: 'best laptop under 80k',
      displayValue: '₹80,000 (80k)',
      numericValueInr: 80000,
      unit: 'K',
      strictPrefixMatch: true,
      score: 0.92,
      matchingProductCount: 24,
      inventoryConfirmed: true,
      reason: 'Strict numeric prefix match',
    },
  ],
  flexibleParameterSuggestions: [
    {
      completedQuery: 'best laptop under 75k',
      displayValue: '₹75,000 (75k)',
      numericValueInr: 75000,
      unit: 'K',
      strictPrefixMatch: false,
      score: 0.65,
      matchingProductCount: 18,
      inventoryConfirmed: true,
      reason: 'Flexible budget alternative',
    },
  ],
  detectedIntent: {
    intent: 'PRODUCT_SEARCH',
    category: 'Laptops',
    parameter: 'BUDGET',
    operator: 'UNDER',
    numericPrefix: '8',
    unit: 'INR',
    rawPhrase: 'best laptop under',
  },
  metrics: {
    latencyNanos: 120_000,
    retrievalNanos: 38_000,
    intelligenceNanos: 82_000,
    candidateCount: 14,
    returnedCount: 1,
    termsScanned: 0,
    trieNodesVisited: 64,
    cacheHit: false,
    incrementalHit: true,
    incrementalCharsReused: 9,
    typoFallbackUsed: true,
  },
  rankingNote: 'Optimised Smart Search ranks exact-prefix Trie candidates.',
};

const mockLinearResponse: SearchResponse = {
  engine: 'LINEAR',
  query: 'wireless h',
  normalizedQuery: 'wireless h',
  userId: 'demo-laptop-pro',
  suggestions: [
    {
      termId: 100,
      text: 'wireless headphones',
      normalizedText: 'wireless headphones',
      productId: 49,
      productName: 'Anker Soundcore Q45',
      brand: 'Anker',
      category: 'Audio',
      priceInr: 12900,
      termType: 'PHRASE',
      source: 'EXACT_PREFIX_LINEAR',
      score: 0,
      scoreBreakdown: null,
      explanation: 'Dictionary order prefix match #1 (no ranking or personalisation)',
      editDistance: null,
    },
  ],
  relatedSuggestions: [],
  typoSuggestions: [],
  parameterSuggestions: [],
  flexibleParameterSuggestions: [],
  detectedIntent: null,
  metrics: {
    latencyNanos: 850_000,
    retrievalNanos: 820_000,
    intelligenceNanos: 0,
    candidateCount: 14,
    returnedCount: 1,
    termsScanned: 12000,
    trieNodesVisited: 0,
    cacheHit: false,
    incrementalHit: false,
    incrementalCharsReused: 0,
    typoFallbackUsed: false,
  },
  rankingNote: 'Naive Linear Search scans all 12000 dictionary entries in alphabetical order.',
};

const mockCompareResponse: CompareSearchResponse = {
  query: 'wireless h',
  limit: 6,
  userId: 'demo-laptop-pro',
  linear: mockLinearResponse,
  smart: mockSmartResponse,
  comparisonSummary: {
    retrievalSpeedupRatio: 21.58,
    endToEndSpeedupRatio: 7.08,
    linearTermsScanned: 12000,
    smartTrieNodesVisited: 64,
    linearExactCount: 14,
    smartExactCount: 14,
    smartCacheHit: false,
    explanation: 'Linear scanned 12000 terms vs Smart Trie visited 64 nodes.',
  },
};

describe('SearchSmart App UI & Integration Tests', () => {
  beforeEach(() => {
    vi.spyOn(searchApi, 'getMetricsSnapshot').mockResolvedValue(mockMetricsSnapshot);
    vi.spyOn(searchApi, 'getUserProfile').mockResolvedValue(mockProfile);
    vi.spyOn(searchApi, 'searchSmart').mockResolvedValue(mockSmartResponse);
    vi.spyOn(searchApi, 'searchLinear').mockResolvedValue(mockLinearResponse);
    vi.spyOn(searchApi, 'searchCompare').mockResolvedValue(mockCompareResponse);
    vi.spyOn(searchApi, 'recordSelection').mockResolvedValue({
      recorded: true,
      userId: 'demo-laptop-pro',
      profileVersion: 5,
      termId: 101,
      productId: 50,
      selectedParameterValueInr: null,
      message: 'Selection recorded',
    });
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('displays 12,000+ unique terms and per-engine metrics in live dashboard', async () => {
    render(<App />);
    await waitFor(() => {
      expect(screen.getByTestId('unique-term-count')).toHaveTextContent('12,000');
    });
    expect(screen.getByTestId('linear-req-count')).toHaveTextContent('4');
    expect(screen.getByTestId('smart-req-count')).toHaveTextContent('6');
  });

  it('switches between Naive/Linear and Optimised/Smart tabs keeping identical query', async () => {
    render(<App />);
    const debounceSelect = screen.getByLabelText(/Debounce/i);
    fireEvent.change(debounceSelect, { target: { value: '0' } });

    const input = screen.getByRole('combobox', { name: /Search products/i });
    fireEvent.change(input, { target: { value: 'wireless h' } });

    await waitFor(() => {
      expect(searchApi.searchSmart).toHaveBeenCalled();
    });
    expect(screen.getByTestId('strict-param-group')).toBeInTheDocument();
    expect(screen.getByTestId('flexible-param-group')).toBeInTheDocument();
    expect(screen.getByTestId('typo-section')).toBeInTheDocument();
    expect(screen.getByTestId('related-section')).toBeInTheDocument();

    fireEvent.click(screen.getByTestId('tab-linear'));
    await waitFor(() => {
      expect(searchApi.searchLinear).toHaveBeenCalled();
    });
    expect(screen.getByTestId('results-linear')).toBeInTheDocument();
  });

  it('toggles layout to side-by-side comparison where one shared input drives both engines', async () => {
    render(<App />);
    fireEvent.change(screen.getByLabelText(/Debounce/i), { target: { value: '0' } });
    fireEvent.click(screen.getByTestId('change-layout-btn'));

    expect(screen.getByTestId('compare-container')).toBeInTheDocument();
    expect(screen.getByTestId('compare-col-linear')).toBeInTheDocument();
    expect(screen.getByTestId('compare-col-smart')).toBeInTheDocument();

    const sharedInput = screen.getByRole('combobox', { name: /Search products/i });
    fireEvent.change(sharedInput, { target: { value: 'wireless h' } });

    await waitFor(() => {
      expect(searchApi.searchCompare).toHaveBeenCalledWith(
        'wireless h',
        6,
        'demo-laptop-pro',
        expect.any(String),
        expect.any(AbortSignal),
      );
    });
    expect(screen.getByTestId('metrics-strip-linear')).toBeInTheDocument();
    expect(screen.getByTestId('metrics-strip-smart')).toBeInTheDocument();
  });

  it('enters full-screen and restores the exact prior layout on second click', () => {
    render(<App />);
    const grid = screen.getByTestId('workspace-grid');
    expect(grid).toHaveAttribute('data-layout', 'SINGLE');
    expect(grid).toHaveAttribute('data-fullscreen', 'false');

    // Switch to COMPARE, enter fullscreen, then exit -> must still be COMPARE
    fireEvent.click(screen.getByTestId('change-layout-btn'));
    expect(grid).toHaveAttribute('data-layout', 'COMPARE');

    fireEvent.click(screen.getByTestId('fullscreen-toggle'));
    expect(grid).toHaveAttribute('data-fullscreen', 'true');
    expect(screen.queryByLabelText('Live Metrics Dashboard')).not.toBeInTheDocument();

    fireEvent.click(screen.getByTestId('fullscreen-toggle'));
    expect(grid).toHaveAttribute('data-fullscreen', 'false');
    expect(grid).toHaveAttribute('data-layout', 'COMPARE');
    expect(screen.getByLabelText('Live Metrics Dashboard')).toBeInTheDocument();
  });

  it('supports keyboard navigation, Tab inline completion, and Enter selection recording', async () => {
    render(<App />);
    fireEvent.change(screen.getByLabelText(/Debounce/i), { target: { value: '0' } });

    const input = screen.getByRole('combobox', { name: /Search products/i });
    fireEvent.change(input, { target: { value: 'wireless h' } });

    await waitFor(() => {
      expect(screen.getByTestId('inline-ghost')).toBeInTheDocument();
    });

    // Tab accepts genuine inline completion
    fireEvent.keyDown(input, { key: 'Tab' });
    expect((input as HTMLInputElement).value).toBe('wireless headphones noise cancelling');

    // ArrowDown highlights first option and Enter records selection
    fireEvent.keyDown(input, { key: 'ArrowDown' });
    fireEvent.keyDown(input, { key: 'Enter' });

    await waitFor(() => {
      expect(searchApi.recordSelection).toHaveBeenCalledWith(
        expect.objectContaining({ userId: 'demo-laptop-pro', termId: 101, productId: 50 }),
      );
    });
  });

  it('discards stale slower responses when a newer query resolves first', async () => {
    let resolveSlow!: (v: SearchResponse) => void;
    const slowPromise = new Promise<SearchResponse>((res) => {
      resolveSlow = res;
    });

    const fastResponse: SearchResponse = {
      ...mockSmartResponse,
      query: 'sony',
      normalizedQuery: 'sony',
      suggestions: [
        {
          ...mockSmartResponse.suggestions[0],
          termId: 777,
          text: 'Sony WH-1000XM5',
          normalizedText: 'sony wh-1000xm5',
        },
      ],
    };

    vi.spyOn(searchApi, 'searchSmart')
      .mockReturnValueOnce(slowPromise)
      .mockResolvedValueOnce(fastResponse);

    render(<App />);
    fireEvent.change(screen.getByLabelText(/Debounce/i), { target: { value: '0' } });
    const input = screen.getByRole('combobox', { name: /Search products/i });

    fireEvent.change(input, { target: { value: 'wir' } });
    fireEvent.change(input, { target: { value: 'sony' } });

    await waitFor(() => {
      expect(screen.getByText('Sony WH-1000XM5')).toBeInTheDocument();
    });

    // Now resolve the older slower request — UI MUST ignore it and keep Sony
    resolveSlow(mockSmartResponse);
    await waitFor(() => {
      expect(screen.getByText('Sony WH-1000XM5')).toBeInTheDocument();
    });
    expect(screen.queryByText('wireless headphones noise cancelling')).not.toBeInTheDocument();
  });
});
