import React, { useState } from 'react';
import {
  Activity,
  BarChart3,
  Database,
  Flame,
  Play,
  RotateCcw,
  TrendingUp,
  UserCheck,
} from 'lucide-react';
import { formatBytes, formatNanos } from '../services/api';
import type {
  FullBenchmarkReport,
  MetricsSnapshot,
  UserProfileSummary,
} from '../types/search';

interface MetricsDashboardProps {
  snapshot: MetricsSnapshot | null;
  benchmarkReport: FullBenchmarkReport | null;
  benchmarkRunning: boolean;
  benchmarkProgress: string;
  benchmarkError: string;
  userProfile: UserProfileSummary | null;
  rawKeystrokes: number;
  debouncedRequests: number;
  onResetMetrics: () => void;
  onRunBenchmark: () => void;
}

export const MetricsDashboard: React.FC<MetricsDashboardProps> = ({
  snapshot,
  benchmarkReport,
  benchmarkRunning,
  benchmarkProgress,
  benchmarkError,
  userProfile,
  rawKeystrokes,
  debouncedRequests,
  onResetMetrics,
  onRunBenchmark,
}) => {
  const [activeTab, setActiveTab] = useState<'LIVE' | 'BENCHMARK'>('LIVE');

  const linear = snapshot?.linear;
  const smart = snapshot?.smart;
  const catalog = snapshot?.catalog;

  const maxAvgLatency = Math.max(
    linear?.averageLatencyNanos ?? 1,
    smart?.averageLatencyNanos ?? 1,
    1,
  );
  const maxWork = Math.max(
    linear?.averageTermsScanned ?? 1,
    smart?.averageTrieNodesVisited ?? 1,
    1,
  );

  return (
    <aside className="metrics-dashboard" aria-label="Live Metrics Dashboard">
      <div className="dashboard-header">
        <div className="dashboard-tabs" role="tablist">
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'LIVE'}
            className={`dash-tab ${activeTab === 'LIVE' ? 'active' : ''}`}
            onClick={() => setActiveTab('LIVE')}
          >
            <Activity size={14} /> Live Metrics
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'BENCHMARK'}
            className={`dash-tab ${activeTab === 'BENCHMARK' ? 'active' : ''}`}
            onClick={() => setActiveTab('BENCHMARK')}
          >
            <BarChart3 size={14} /> Benchmarks
          </button>
        </div>
        <button
          type="button"
          className="mini-action-btn"
          onClick={onResetMetrics}
          title="Reset live counters"
        >
          <RotateCcw size={13} /> Reset
        </button>
      </div>

      {activeTab === 'LIVE' ? (
        <div className="dashboard-body">
          {/* Index Summary */}
          <div className="dash-card">
            <div className="dash-card-title">
              <Database size={14} /> Search Index (Built Once at Startup)
            </div>
            <div className="stat-grid-2">
              <div className="stat-box">
                <span className="stat-label">Unique Terms</span>
                <span className="stat-value" data-testid="unique-term-count">
                  {catalog ? catalog.uniqueTermCount.toLocaleString() : '—'}
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Products</span>
                <span className="stat-value">
                  {catalog ? catalog.productCount.toLocaleString() : '—'}
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Radix Trie Build</span>
                <span className="stat-value">
                  {catalog ? formatNanos(catalog.trieBuildTimeNanos) : '—'}
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Index Memory</span>
                <span className="stat-value">
                  {catalog ? formatBytes(catalog.estimatedMemoryBytes) : '—'}
                </span>
              </div>
            </div>
          </div>

          {/* Clean Per-Engine Performance Comparison */}
          <div className="dash-card">
            <div className="dash-card-title">Live Speed Comparison</div>
            <table className="metric-table">
              <thead>
                <tr>
                  <th>Metric</th>
                  <th>Linear</th>
                  <th>Optimised</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td>Queries</td>
                  <td data-testid="linear-req-count">{linear?.totalRequests ?? 0}</td>
                  <td data-testid="smart-req-count">{smart?.totalRequests ?? 0}</td>
                </tr>
                <tr>
                  <td>Avg Latency</td>
                  <td>{formatNanos(linear?.averageLatencyNanos ?? 0)}</td>
                  <td className="speedup-cell">{formatNanos(smart?.averageLatencyNanos ?? 0)}</td>
                </tr>
                <tr>
                  <td>Median Latency</td>
                  <td>{formatNanos(linear?.medianLatencyNanos ?? 0)}</td>
                  <td className="speedup-cell">{formatNanos(smart?.medianLatencyNanos ?? 0)}</td>
                </tr>
                <tr>
                  <td>Retrieval Only</td>
                  <td>{formatNanos(linear?.averageRetrievalNanos ?? 0)}</td>
                  <td className="speedup-cell">{formatNanos(smart?.averageRetrievalNanos ?? 0)}</td>
                </tr>
                <tr>
                  <td>Work / Query</td>
                  <td>{Math.round(linear?.averageTermsScanned ?? 0).toLocaleString()} scanned</td>
                  <td className="speedup-cell">
                    {Math.round(smart?.averageTrieNodesVisited ?? 0).toLocaleString()} nodes
                  </td>
                </tr>
              </tbody>
            </table>

            {/* Visual comparative bars */}
            <div className="bar-compare">
              <div className="bar-row">
                <span className="bar-lbl">Linear Time</span>
                <div className="bar-track">
                  <div
                    className="bar-fill bar-linear"
                    style={{
                      width: `${Math.min(100, ((linear?.averageLatencyNanos ?? 0) / maxAvgLatency) * 100)}%`,
                    }}
                  />
                </div>
              </div>
              <div className="bar-row">
                <span className="bar-lbl">Smart Time</span>
                <div className="bar-track">
                  <div
                    className="bar-fill bar-smart"
                    style={{
                      width: `${Math.min(100, ((smart?.averageLatencyNanos ?? 0) / maxAvgLatency) * 100)}%`,
                    }}
                  />
                </div>
              </div>
              <div className="bar-row">
                <span className="bar-lbl">Linear Work</span>
                <div className="bar-track">
                  <div
                    className="bar-fill bar-linear"
                    style={{
                      width: `${Math.min(100, ((linear?.averageTermsScanned ?? 0) / maxWork) * 100)}%`,
                    }}
                  />
                </div>
              </div>
              <div className="bar-row">
                <span className="bar-lbl">Smart Work</span>
                <div className="bar-track">
                  <div
                    className="bar-fill bar-smart"
                    style={{
                      width: `${Math.min(100, ((smart?.averageTrieNodesVisited ?? 0) / maxWork) * 100)}%`,
                    }}
                  />
                </div>
              </div>
            </div>
          </div>

          {/* LRU Cache & Debounce Summary */}
          <div className="dash-card">
            <div className="dash-card-title">LRU Cache & Request Efficiency</div>
            <div className="stat-grid-2">
              <div className="stat-box">
                <span className="stat-label">Cache Hit Rate</span>
                <span className="stat-value">
                  {((smart?.cacheHitRate ?? 0) * 100).toFixed(1)}%
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Hits / Misses</span>
                <span className="stat-value">
                  {smart?.cacheHits ?? 0} / {smart?.cacheMisses ?? 0}
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Cache Hit Speed</span>
                <span className="stat-value">
                  {formatNanos(smart?.averageCacheHitLatencyNanos ?? 0)}
                </span>
              </div>
              <div className="stat-box">
                <span className="stat-label">Keystrokes → API</span>
                <span className="stat-value">
                  {rawKeystrokes} → {debouncedRequests}
                </span>
              </div>
            </div>
          </div>

          {/* Trending & Popularity */}
          <div className="dash-card">
            <div className="dash-card-title">
              <Flame size={14} /> Trending (Recent) & <TrendingUp size={14} /> Popular (All-Time)
            </div>
            <div className="trend-cols">
              <div>
                <div className="sub-kicker">Trending Now</div>
                <ul className="mini-list">
                  {(snapshot?.topTrendingTerms ?? []).slice(0, 4).map((t) => (
                    <li key={`tr-${t}`}>{t}</li>
                  ))}
                </ul>
              </div>
              <div>
                <div className="sub-kicker">Most Popular</div>
                <ul className="mini-list">
                  {(snapshot?.topPopularTerms ?? []).slice(0, 4).map((t) => (
                    <li key={`pop-${t}`}>{t}</li>
                  ))}
                </ul>
              </div>
            </div>
          </div>

          {/* Active User Profile */}
          {userProfile && (
            <div className="dash-card">
              <div className="dash-card-title">
                <UserCheck size={14} /> Personalisation Profile ({userProfile.userId})
              </div>
              <div className="profile-tags">
                {Object.entries(userProfile.categoryPreferences).map(([cat, count]) => (
                  <span key={cat} className="pref-pill">
                    {cat} ({count})
                  </span>
                ))}
                {Object.entries(userProfile.brandPreferences).map(([brand, count]) => (
                  <span key={brand} className="pref-pill pill-brand">
                    {brand} ({count})
                  </span>
                ))}
                {Object.keys(userProfile.categoryPreferences).length === 0 && (
                  <span className="muted-sm">Click any suggestion to build live preferences.</span>
                )}
              </div>
            </div>
          )}
        </div>
      ) : (
        <div className="dashboard-body">
          <div className="dash-card">
            <div className="dash-card-header-row">
              <div className="dash-card-title">Retrieval Scaling (JVM Warmed)</div>
              <button
                type="button"
                className="mini-action-btn primary"
                onClick={onRunBenchmark}
                disabled={benchmarkRunning}
              >
                <Play size={12} /> {benchmarkRunning ? 'Running…' : 'Run Suite'}
              </button>
            </div>
            {benchmarkProgress && <p role="status">{benchmarkProgress}</p>}
            {benchmarkError && <p role="alert">{benchmarkError}</p>}
            {benchmarkReport ? (
              <>
                <div className="env-strip">
                  Java {benchmarkReport.environment.javaVersion} ·{' '}
                  {benchmarkReport.environment.availableProcessors} CPUs
                </div>
                <table className="metric-table compact">
                  <thead>
                    <tr>
                      <th>Terms</th>
                      <th>Linear Med</th>
                      <th>Trie Med</th>
                      <th>Speedup</th>
                    </tr>
                  </thead>
                  <tbody>
                    {benchmarkReport.retrievalScaling.map((row) => (
                      <tr key={row.actualUniqueTerms}>
                        <td>{row.actualUniqueTerms.toLocaleString()}</td>
                        <td>{formatNanos(row.linearMedianNanos)}</td>
                        <td>{formatNanos(row.trieMedianNanos)}</td>
                        <td className="speedup-cell">{row.retrievalSpeedupMedian.toFixed(1)}×</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </>
            ) : (
              !benchmarkRunning && !benchmarkError && <p className="muted-sm">Run the full suite across 1,000–100,000 terms.</p>
            )}
          </div>

          {benchmarkReport && (
            <>
              <div className="dash-card">
                <div className="dash-card-title">End-to-End Speed (Cache Miss vs Hit)</div>
                <table className="metric-table compact">
                  <thead>
                    <tr>
                      <th>Scenario</th>
                      <th>Median</th>
                      <th>Throughput</th>
                    </tr>
                  </thead>
                  <tbody>
                    {benchmarkReport.endToEnd.map((row) => (
                      <tr key={row.scenario}>
                        <td>{row.scenario.replace(/_/g, ' ')}</td>
                        <td className="speedup-cell">{formatNanos(row.medianNanos)}</td>
                        <td>{Math.round(row.throughputOpsSec).toLocaleString()} ops/s</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              <div className="dash-card">
                <div className="dash-card-title">
                  Recommendation Quality ({benchmarkReport.relevance.labelledQueryCount} Queries)
                </div>
                <table className="metric-table compact">
                  <thead>
                    <tr>
                      <th>Metric</th>
                      <th>Linear</th>
                      <th>Smart</th>
                    </tr>
                  </thead>
                  <tbody>
                    <tr>
                      <td>Precision@5</td>
                      <td>{benchmarkReport.relevance.linearAvgPrecisionAt5.toFixed(3)}</td>
                      <td className="speedup-cell">
                        {benchmarkReport.relevance.smartAvgPrecisionAt5.toFixed(3)}
                      </td>
                    </tr>
                    <tr>
                      <td>Recall@5</td>
                      <td>{benchmarkReport.relevance.linearAvgRecallAt5.toFixed(3)}</td>
                      <td className="speedup-cell">
                        {benchmarkReport.relevance.smartAvgRecallAt5.toFixed(3)}
                      </td>
                    </tr>
                    <tr>
                      <td>MRR (Top-1)</td>
                      <td>{benchmarkReport.relevance.linearAvgMrr.toFixed(3)}</td>
                      <td className="speedup-cell">
                        {benchmarkReport.relevance.smartAvgMrr.toFixed(3)}
                      </td>
                    </tr>
                    <tr>
                      <td>NDCG@5</td>
                      <td>{benchmarkReport.relevance.linearAvgNdcgAt5.toFixed(3)}</td>
                      <td className="speedup-cell">
                        {benchmarkReport.relevance.smartAvgNdcgAt5.toFixed(3)}
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      )}
    </aside>
  );
};
