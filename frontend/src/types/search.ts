export type EngineType = 'LINEAR' | 'SMART';
export type LayoutMode = 'SINGLE' | 'COMPARE';

export type TermType = 'PRODUCT' | 'BRAND' | 'CATEGORY' | 'ALIAS' | 'PHRASE';

export type SuggestionSource =
  | 'EXACT_PREFIX_LINEAR'
  | 'EXACT_PREFIX_SMART'
  | 'RELATED_PRODUCT'
  | 'TYPO_CORRECTION'
  | 'PARAMETER_STRICT'
  | 'PARAMETER_FLEXIBLE';

export interface ScoreBreakdown {
  prefixRelevance: number;
  graphContext: number;
  userPreference: number;
  globalPopularity: number;
  trendingBoost: number;
  finalScore: number;
}

export interface SearchCandidate {
  termId: number;
  text: string;
  normalizedText: string;
  productId: number;
  productName: string;
  brand: string;
  category: string;
  priceInr: number;
  termType: TermType;
  source: SuggestionSource;
  score: number;
  scoreBreakdown: ScoreBreakdown | null;
  explanation: string;
  editDistance: number | null;
}

export interface SearchIntent {
  intent: string;
  category: string;
  parameter: string;
  operator: string;
  numericPrefix: string;
  unit: string;
  rawPhrase: string;
}

export interface ParameterSuggestion {
  completedQuery: string;
  displayValue: string;
  numericValueInr: number;
  unit: string;
  strictPrefixMatch: boolean;
  score: number;
  matchingProductCount: number;
  inventoryConfirmed: boolean;
  reason: string;
}

export interface SearchMetrics {
  latencyNanos: number;
  retrievalNanos: number;
  intelligenceNanos: number;
  candidateCount: number;
  returnedCount: number;
  termsScanned: number;
  trieNodesVisited: number;
  cacheHit: boolean;
  incrementalHit: boolean;
  incrementalCharsReused: number;
  typoFallbackUsed: boolean;
}

export interface SearchResponse {
  engine: EngineType;
  query: string;
  normalizedQuery: string;
  userId: string;
  suggestions: SearchCandidate[];
  relatedSuggestions: SearchCandidate[];
  typoSuggestions: SearchCandidate[];
  parameterSuggestions: ParameterSuggestion[];
  flexibleParameterSuggestions: ParameterSuggestion[];
  detectedIntent: SearchIntent | null;
  metrics: SearchMetrics;
  rankingNote: string;
}

export interface CompareSearchResponse {
  query: string;
  limit: number;
  userId: string;
  linear: SearchResponse;
  smart: SearchResponse;
  comparisonSummary: {
    retrievalSpeedupRatio: number;
    endToEndSpeedupRatio: number;
    linearTermsScanned: number;
    smartTrieNodesVisited: number;
    linearExactCount: number;
    smartExactCount: number;
    smartCacheHit: boolean;
    explanation: string;
  };
}

export interface CatalogSummary {
  productCount: number;
  uniqueTermCount: number;
  rawTermsGeneratedBeforeDedupe: number;
  dictionaryBuildTimeNanos: number;
  trieBuildTimeNanos: number;
  trieNodeCount: number;
  estimatedMemoryBytes: number;
  termCountsByType: Record<string, number>;
  productCountsByCategory: Record<string, number>;
  syntheticData: boolean;
  seed: number;
  ready: boolean;
}

export interface EngineMetricSummary {
  engine: string;
  totalRequests: number;
  lastLatencyNanos: number;
  averageLatencyNanos: number;
  medianLatencyNanos: number;
  p95LatencyNanos: number;
  averageRetrievalNanos: number;
  throughputRequestsPerSecond: number;
  averageTermsScanned: number;
  averageTrieNodesVisited: number;
  averageCandidateCount: number;
  cacheHits: number;
  cacheMisses: number;
  cacheHitRate: number;
  averageCacheHitLatencyNanos: number;
  averageCacheMissLatencyNanos: number;
  incrementalHits: number;
  typoFallbacks: number;
}

export interface MetricsSnapshot {
  capturedAt: string;
  sinceResetAt: string;
  catalog: CatalogSummary;
  linear: EngineMetricSummary;
  smart: EngineMetricSummary;
  cacheCurrentSize: number;
  cacheMaxSize: number;
  topTrendingTerms: string[];
  topPopularTerms: string[];
  syntheticDataNotice: boolean;
}

export interface UserProfileSummary {
  userId: string;
  profileVersion: number;
  recentSearches: string[];
  categoryPreferences: Record<string, number>;
  brandPreferences: Record<string, number>;
  parameterSelectionCounts: Record<string, Record<string, number>>;
  syntheticSeeded: boolean;
}

export interface SelectionRequest {
  userId: string;
  termId?: number;
  productId?: number;
  query?: string;
  parameterCategory?: string;
  selectedParameterValueInr?: number;
}

export interface SelectionResponse {
  recorded: boolean;
  userId: string;
  profileVersion: number;
  termId: number | null;
  productId: number | null;
  selectedParameterValueInr: number | null;
  message: string;
}

export interface ScalingRow {
  requestedUniqueTerms: number;
  actualUniqueTerms: number;
  dictionaryBuildTimeNanos: number;
  trieBuildTimeNanos: number;
  trieNodeCount: number;
  estimatedTrieMemoryBytes: number;
  linearAvgNanos: number;
  linearMedianNanos: number;
  linearP95Nanos: number;
  linearThroughputOpsSec: number;
  linearAvgTermsScanned: number;
  trieAvgNanos: number;
  trieMedianNanos: number;
  trieP95Nanos: number;
  trieThroughputOpsSec: number;
  trieAvgNodesVisited: number;
  retrievalSpeedupMedian: number;
  candidateSetsIdentical: boolean;
}

export interface EndToEndRow {
  scenario: string;
  iterations: number;
  avgNanos: number;
  medianNanos: number;
  p95Nanos: number;
  throughputOpsSec: number;
  note: string;
}

export interface QueryRelevanceResult {
  query: string;
  userId: string;
  relevantTargets: string[];
  linearPrecisionAt5: number;
  linearRecallAt5: number;
  linearMrr: number;
  linearNdcgAt5: number;
  smartPrecisionAt5: number;
  smartRecallAt5: number;
  smartMrr: number;
  smartNdcgAt5: number;
}

export interface RelevanceReport {
  methodologyNote: string;
  labelledQueryCount: number;
  linearAvgPrecisionAt5: number;
  linearAvgRecallAt5: number;
  linearAvgMrr: number;
  linearAvgNdcgAt5: number;
  smartAvgPrecisionAt5: number;
  smartAvgRecallAt5: number;
  smartAvgMrr: number;
  smartAvgNdcgAt5: number;
  perQuery: QueryRelevanceResult[];
}

export interface FullBenchmarkReport {
  environment: {
    javaVersion: string;
    javaVendor: string;
    osName: string;
    osArch: string;
    availableProcessors: number;
    maxHeapBytes: number;
    datasetSeed: number;
    executedAt: string;
  };
  warmupRounds: number;
  measuredRounds: number;
  querySetSize: number;
  retrievalScaling: ScalingRow[];
  endToEnd: EndToEndRow[];
  relevance: RelevanceReport;
}
