import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Columns2,
  Maximize2,
  Minimize2,
  PanelLeft,
  Sparkles,
  ListOrdered,
  User,
  SlidersHorizontal,
} from 'lucide-react';
import { searchApi } from './services/api';
import { useDebounce } from './hooks/useDebounce';
import { SearchInput } from './components/SearchInput';
import { SuggestionPanel } from './components/SuggestionPanel';
import { EngineMetricsStrip } from './components/EngineMetricsStrip';
import { MetricsDashboard } from './components/MetricsDashboard';
import type {
  CompareSearchResponse,
  EngineType,
  FullBenchmarkReport,
  LayoutMode,
  MetricsSnapshot,
  ParameterSuggestion,
  SearchCandidate,
  SearchResponse,
  UserProfileSummary,
} from './types/search';

const DEMO_USERS = [
  { id: 'anonymous', label: 'Anonymous (Neutral)' },
  { id: 'demo-laptop-pro', label: 'Laptop Pro (ASUS/Apple · 80k)' },
  { id: 'demo-audio-lover', label: 'Audio Lover (Sony/Bose)' },
  { id: 'demo-skincare-fan', label: 'Skincare Fan (Minimalist/L\'Oreal)' },
];

const SAMPLE_QUERIES = [
  'wireless h',
  'best laptop under 8',
  'wirelesz',
  'sony',
  'skin care',
  'hair serum',
];

export const App: React.FC = () => {
  const [layoutMode, setLayoutMode] = useState<LayoutMode>('SINGLE');
  const [activeEngine, setActiveEngine] = useState<EngineType>('SMART');
  const [isFullscreen, setIsFullscreen] = useState<boolean>(false);

  const [query, setQuery] = useState<string>('');
  const [limit, setLimit] = useState<number>(6);
  const [userId, setUserId] = useState<string>('demo-laptop-pro');
  const [debounceMs, setDebounceMs] = useState<number>(150);

  const [linearResponse, setLinearResponse] = useState<SearchResponse | null>(null);
  const [smartResponse, setSmartResponse] = useState<SearchResponse | null>(null);
  const [compareSummary, setCompareSummary] = useState<
    CompareSearchResponse['comparisonSummary'] | null
  >(null);

  const [loading, setLoading] = useState<boolean>(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [dropdownOpen, setDropdownOpen] = useState<boolean>(true);
  const [activeIndex, setActiveIndex] = useState<number>(-1);

  const [metricsSnapshot, setMetricsSnapshot] = useState<MetricsSnapshot | null>(null);
  const [userProfile, setUserProfile] = useState<UserProfileSummary | null>(null);
  const [benchmarkReport, setBenchmarkReport] = useState<FullBenchmarkReport | null>(null);
  const [benchmarkProgress, setBenchmarkProgress] = useState("");
  const [benchmarkError, setBenchmarkError] = useState("");
  const [benchmarkRunning, setBenchmarkRunning] = useState<boolean>(false);
  const [selectionToast, setSelectionToast] = useState<string | null>(null);

  const [rawKeystrokes, setRawKeystrokes] = useState<number>(0);
  const [debouncedRequests, setDebouncedRequests] = useState<number>(0);

  const sessionIdRef = useRef<string>(`session-${Math.random().toString(36).slice(2, 10)}`);
  const requestSeqRef = useRef<number>(0);
  const abortControllerRef = useRef<AbortController | null>(null);

  const debouncedQuery = useDebounce(query, debounceMs);

  const handleQueryChange = useCallback((next: string) => {
    setQuery(next);
    setRawKeystrokes((c) => c + 1);
  }, []);

  // Load initial metrics, profile, and latest benchmark report
  const refreshMetrics = useCallback(async () => {
    try {
      const snap = await searchApi.getMetricsSnapshot();
      setMetricsSnapshot(snap);
    } catch {
      // Non-fatal during startup or backend restart
    }
  }, []);

  const refreshProfile = useCallback(async (uid: string) => {
    try {
      const prof = await searchApi.getUserProfile(uid);
      setUserProfile(prof);
    } catch {
      // Ignore transient errors
    }
  }, []);

  useEffect(() => {
    void refreshMetrics();
    void refreshProfile(userId);
  }, [refreshMetrics, refreshProfile, userId]);

  // Poll /api/v1/metrics/snapshot every 1 second while dashboard is visible
  useEffect(() => {
    if (isFullscreen) {
      return;
    }
    const interval = window.setInterval(() => {
      void refreshMetrics();
    }, 1000);
    return () => window.clearInterval(interval);
  }, [isFullscreen, refreshMetrics]);

  // Execute search on debouncedQuery / engine / layout / userId / limit change with stale-response discarding
  useEffect(() => {
    const trimmed = debouncedQuery.trim();
    if (!trimmed) {
      if (abortControllerRef.current) {
        abortControllerRef.current.abort();
      }
      setLinearResponse(null);
      setSmartResponse(null);
      setCompareSummary(null);
      setErrorMessage(null);
      setLoading(false);
      return;
    }

    if (abortControllerRef.current) {
      abortControllerRef.current.abort();
    }
    const controller = new AbortController();
    abortControllerRef.current = controller;
    const seq = ++requestSeqRef.current;

    setLoading(true);
    setErrorMessage(null);
    setDebouncedRequests((c) => c + 1);

    const run = async () => {
      try {
        if (layoutMode === 'COMPARE') {
          const res = await searchApi.searchCompare(
            debouncedQuery,
            limit,
            userId,
            sessionIdRef.current,
            controller.signal,
          );
          if (seq !== requestSeqRef.current) return;
          setLinearResponse(res.linear);
          setSmartResponse(res.smart);
          setCompareSummary(res.comparisonSummary);
        } else if (activeEngine === 'LINEAR') {
          const res = await searchApi.searchLinear(
            debouncedQuery,
            limit,
            userId,
            sessionIdRef.current,
            controller.signal,
          );
          if (seq !== requestSeqRef.current) return;
          setLinearResponse(res);
        } else {
          const res = await searchApi.searchSmart(
            debouncedQuery,
            limit,
            userId,
            sessionIdRef.current,
            controller.signal,
          );
          if (seq !== requestSeqRef.current) return;
          setSmartResponse(res);
        }
        void refreshMetrics();
      } catch (err) {
        if (err instanceof DOMException && err.name === 'AbortError') {
          return;
        }
        if (seq !== requestSeqRef.current) return;
        setErrorMessage(err instanceof Error ? err.message : 'Search request failed');
      } finally {
        if (seq === requestSeqRef.current) {
          setLoading(false);
        }
      }
    };

    void run();

    return () => {
      controller.abort();
    };
  }, [debouncedQuery, layoutMode, activeEngine, limit, userId, refreshMetrics]);

  const activeSuggestions: SearchCandidate[] =
    layoutMode === 'COMPARE'
      ? smartResponse?.suggestions ?? linearResponse?.suggestions ?? []
      : activeEngine === 'SMART'
        ? smartResponse?.suggestions ?? []
        : linearResponse?.suggestions ?? [];

  const handleSelectCandidate = async (candidate: SearchCandidate) => {
    setQuery(candidate.text);
    setDropdownOpen(false);
    setActiveIndex(-1);
    try {
      const resp = await searchApi.recordSelection({
        userId,
        termId: candidate.termId > 0 ? candidate.termId : undefined,
        productId: candidate.productId > 0 ? candidate.productId : undefined,
        query,
      });
      setSelectionToast(`Selected "${candidate.text}" · ${resp.message}`);
      void refreshProfile(userId);
      void refreshMetrics();
    } catch {
      // Non-fatal toast fallback
    }
  };

  const handleSelectParameter = async (param: ParameterSuggestion, category: string) => {
    setQuery(param.completedQuery);
    setDropdownOpen(true);
    try {
      const resp = await searchApi.recordSelection({
        userId,
        query: param.completedQuery,
        parameterCategory: category,
        selectedParameterValueInr: param.numericValueInr,
      });
      setSelectionToast(`Budget selected: ${param.displayValue} · ${resp.message}`);
      void refreshProfile(userId);
      void refreshMetrics();
    } catch {
      // Non-fatal
    }
  };

  const handleSubmitRawQuery = () => {
    if (activeSuggestions.length > 0) {
      void handleSelectCandidate(activeSuggestions[0]);
    } else {
      setDropdownOpen(false);
    }
  };

  const handleResetMetrics = async () => {
    try {
      await searchApi.resetMetrics();
      setRawKeystrokes(0);
      setDebouncedRequests(0);
      await refreshMetrics();
    } catch {
      // Ignore
    }
  };

  const handleRunBenchmark = async () => {
    setBenchmarkRunning(true);
    setBenchmarkError('');
    setBenchmarkProgress('Starting full suite…');
    try {
      let status = await searchApi.startBenchmark();
      while (status.state === 'RUNNING') {
        setBenchmarkProgress(status.stage);
        await new Promise<void>((resolve) => window.setTimeout(resolve, 2000));
        status = await searchApi.getBenchmarkStatus();
      }
      if (status.state !== 'COMPLETE' || !status.report) {
        throw new Error(status.state === 'FAILED' ? status.stage : 'The benchmark stopped before returning results.');
      }
      setBenchmarkReport(status.report);
      setBenchmarkProgress(status.stage);
    } catch (error) {
      setBenchmarkProgress('');
      setBenchmarkError(error instanceof Error && !error.message.startsWith('API ')
        ? error.message : 'Could not retrieve benchmark status. Try Run Suite again.');
    } finally {
      setBenchmarkRunning(false);
    }
  };

  const toggleLayout = () => {
    setLayoutMode((prev) => (prev === 'SINGLE' ? 'COMPARE' : 'SINGLE'));
  };

  const toggleFullscreen = () => {
    setIsFullscreen((prev) => !prev);
  };

  const activeSingleResponse = activeEngine === 'SMART' ? smartResponse : linearResponse;

  return (
    <div className={`app-shell ${isFullscreen ? 'is-fullscreen' : ''} layout-${layoutMode.toLowerCase()}`}>
      {/* Top application bar */}
      <header className="top-bar">
        <div className="brand-block">
          <div className="brand-logo">S</div>
          <div>
            <h1 className="brand-title">SearchSmart</h1>
            <p className="brand-subtitle">
              Naive Linear Scan vs Optimised Trie + Contextual Ranking Engine
            </p>
          </div>
        </div>

        <div className="top-controls">
          <label className="control-group" htmlFor="user-selector">
            <User size={14} />
            <span>Demo User</span>
            <select
              id="user-selector"
              value={userId}
              onChange={(e) => setUserId(e.target.value)}
            >
              {DEMO_USERS.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.label}
                </option>
              ))}
            </select>
          </label>

          <label className="control-group" htmlFor="debounce-selector">
            <SlidersHorizontal size={14} />
            <span>Debounce</span>
            <select
              id="debounce-selector"
              value={debounceMs}
              onChange={(e) => setDebounceMs(Number(e.target.value))}
            >
              <option value={0}>0 ms (Off)</option>
              <option value={120}>120 ms</option>
              <option value={150}>150 ms (Default)</option>
              <option value={180}>180 ms</option>
              <option value={250}>250 ms</option>
            </select>
          </label>

          <label className="control-group" htmlFor="limit-selector">
            <span>Top-K</span>
            <select
              id="limit-selector"
              value={limit}
              onChange={(e) => setLimit(Number(e.target.value))}
            >
              <option value={5}>5</option>
              <option value={6}>6</option>
              <option value={8}>8</option>
              <option value={10}>10</option>
            </select>
          </label>
        </div>
      </header>

      {/* Main split workspace: 2/3 Search Experience + 1/3 Live Metrics Dashboard */}
      <main
        className={`workspace-grid ${isFullscreen ? 'grid-fullscreen' : 'grid-split'}`}
        data-testid="workspace-grid"
        data-layout={layoutMode}
        data-fullscreen={String(isFullscreen)}
      >
        {/* Left 2/3 (or full width in fullscreen): Search Experience */}
        <section className="search-panel" aria-label="Search Experience">
          {/* Panel header: Browser-style tabs (in Single mode) + Full-screen control */}
          <div className="search-panel-header">
            {layoutMode === 'SINGLE' ? (
              <div className="browser-tabs" role="tablist" aria-label="Search Engine Tabs">
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeEngine === 'LINEAR'}
                  className={`browser-tab ${activeEngine === 'LINEAR' ? 'active tab-linear' : ''}`}
                  onClick={() => setActiveEngine('LINEAR')}
                  data-testid="tab-linear"
                >
                  <ListOrdered size={15} />
                  <span>Naive / Linear Search</span>
                </button>
                <button
                  type="button"
                  role="tab"
                  aria-selected={activeEngine === 'SMART'}
                  className={`browser-tab ${activeEngine === 'SMART' ? 'active tab-smart' : ''}`}
                  onClick={() => setActiveEngine('SMART')}
                  data-testid="tab-smart"
                >
                  <Sparkles size={15} />
                  <span>Optimised / Smart Search</span>
                </button>
              </div>
            ) : (
              <div className="compare-banner-title">
                <Columns2 size={16} />
                <span>Side-by-Side Engine Comparison — Single Shared Search Input</span>
              </div>
            )}

            <button
              type="button"
              className="fullscreen-btn"
              onClick={toggleFullscreen}
              aria-label={isFullscreen ? 'Exit full screen' : 'Expand search panel'}
              data-testid="fullscreen-toggle"
              title={isFullscreen ? 'Restore previous split layout' : 'Expand search panel full-screen'}
            >
              {isFullscreen ? <Minimize2 size={16} /> : <Maximize2 size={16} />}
              <span>{isFullscreen ? 'Restore Layout' : 'Full Screen'}</span>
            </button>
          </div>

          {/* Shared Search Bar & Sample Chips */}
          <div className="search-bar-stage">
            <SearchInput
              query={query}
              onQueryChange={handleQueryChange}
              suggestions={activeSuggestions}
              activeIndex={activeIndex}
              dropdownOpen={dropdownOpen}
              onDropdownOpenChange={setDropdownOpen}
              onActiveIndexChange={setActiveIndex}
              onSelectCandidate={(c) => void handleSelectCandidate(c)}
              onSubmitRawQuery={handleSubmitRawQuery}
              loading={loading}
              debounceMs={debounceMs}
            />

            <div className="sample-queries">
              <span className="sample-label">Try:</span>
              {SAMPLE_QUERIES.map((sq) => (
                <button
                  key={sq}
                  type="button"
                  className="sample-chip"
                  onClick={() => {
                    handleQueryChange(sq);
                    setDropdownOpen(true);
                  }}
                >
                  {sq}
                </button>
              ))}
            </div>

            {errorMessage && (
              <div className="error-banner" role="alert">
                {errorMessage}
              </div>
            )}
            {selectionToast && (
              <div className="toast-banner" role="status">
                <span>{selectionToast}</span>
                <button type="button" onClick={() => setSelectionToast(null)}>
                  ×
                </button>
              </div>
            )}
          </div>

          {/* Results Body: Single Engine OR Side-by-Side Equal Comparison */}
          {layoutMode === 'SINGLE' ? (
            <div className="single-engine-body">
              <div className="results-scroll">
                <SuggestionPanel
                  response={activeSingleResponse}
                  engineLabel={activeEngine === 'SMART' ? 'Optimised Smart Search' : 'Naive Linear Search'}
                  isSmart={activeEngine === 'SMART'}
                  query={query}
                  activeIndex={activeIndex}
                  listboxId="searchsmart-input-listbox"
                  onSelectCandidate={(c) => void handleSelectCandidate(c)}
                  onSelectParameter={(p, cat) => void handleSelectParameter(p, cat)}
                  onApplyTypoQuery={(txt) => {
                    handleQueryChange(txt);
                    setDropdownOpen(true);
                  }}
                  dropdownOpen={dropdownOpen}
                />
              </div>
              <EngineMetricsStrip
                title={activeEngine === 'SMART' ? 'Optimised / Smart Metrics' : 'Naive / Linear Metrics'}
                response={activeSingleResponse}
                isSmart={activeEngine === 'SMART'}
              />
            </div>
          ) : (
            <div className="compare-body" data-testid="compare-container">
              {compareSummary && (
                <div className="compare-summary-bar">
                  <span>{compareSummary.explanation}</span>
                  <span className="compare-speedup-pill">
                    Retrieval Speedup: {compareSummary.retrievalSpeedupRatio.toFixed(1)}×
                  </span>
                </div>
              )}
              <div className="compare-columns">
                <div className="compare-col col-linear" data-testid="compare-col-linear">
                  <div className="compare-col-header header-linear">
                    <ListOrdered size={15} />
                    <h3>Naive / Linear Search</h3>
                  </div>
                  <div className="results-scroll">
                    <SuggestionPanel
                      response={linearResponse}
                      engineLabel="Naive Linear Search"
                      isSmart={false}
                      query={query}
                      listboxId="compare-linear-listbox"
                      onSelectCandidate={(c) => void handleSelectCandidate(c)}
                      onSelectParameter={(p, cat) => void handleSelectParameter(p, cat)}
                      onApplyTypoQuery={handleQueryChange}
                      dropdownOpen={dropdownOpen}
                    />
                  </div>
                  <EngineMetricsStrip
                    title="Naive / Linear Engine"
                    response={linearResponse}
                    isSmart={false}
                  />
                </div>

                <div className="compare-col col-smart" data-testid="compare-col-smart">
                  <div className="compare-col-header header-smart">
                    <Sparkles size={15} />
                    <h3>Optimised / Smart Search</h3>
                  </div>
                  <div className="results-scroll">
                    <SuggestionPanel
                      response={smartResponse}
                      engineLabel="Optimised Smart Search"
                      isSmart={true}
                      query={query}
                      activeIndex={activeIndex}
                      listboxId="compare-smart-listbox"
                      onSelectCandidate={(c) => void handleSelectCandidate(c)}
                      onSelectParameter={(p, cat) => void handleSelectParameter(p, cat)}
                      onApplyTypoQuery={(txt) => {
                        handleQueryChange(txt);
                        setDropdownOpen(true);
                      }}
                      dropdownOpen={dropdownOpen}
                    />
                  </div>
                  <EngineMetricsStrip
                    title="Optimised / Smart Engine"
                    response={smartResponse}
                    isSmart={true}
                  />
                </div>
              </div>
            </div>
          )}

          {/* Bottom footer with Change Layout control */}
          <div className="search-panel-footer">
            <span className="footer-caption">
              Synthetic e-commerce dataset · Exact-prefix matches are strictly separated from
              related products, typo suggestions, and flexible budget alternatives.
            </span>
            <button
              type="button"
              className="change-layout-btn"
              onClick={toggleLayout}
              data-testid="change-layout-btn"
            >
              {layoutMode === 'SINGLE' ? <Columns2 size={15} /> : <PanelLeft size={15} />}
              <span>
                {layoutMode === 'SINGLE'
                  ? 'Change layout: Side-by-Side Comparison'
                  : 'Change layout: Single Engine + Dashboard'}
              </span>
            </button>
          </div>
        </section>

        {/* Right 1/3: Live Metrics Dashboard (hidden only while in Full Screen mode) */}
        {!isFullscreen && (
          <MetricsDashboard
            snapshot={metricsSnapshot}
            benchmarkReport={benchmarkReport}
            benchmarkRunning={benchmarkRunning}
            benchmarkProgress={benchmarkProgress}
            benchmarkError={benchmarkError}
            userProfile={userProfile}
            rawKeystrokes={rawKeystrokes}
            debouncedRequests={debouncedRequests}
            onResetMetrics={() => void handleResetMetrics()}
            onRunBenchmark={() => void handleRunBenchmark()}
          />
        )}
      </main>
    </div>
  );
};

export default App;
