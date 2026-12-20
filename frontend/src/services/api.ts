import type {
  CatalogSummary,
  CompareSearchResponse,
  FullBenchmarkReport,
  MetricsSnapshot,
  SearchResponse,
  SelectionRequest,
  SelectionResponse,
  UserProfileSummary,
} from '../types/search';

interface BenchmarkStatus {
  state: 'IDLE' | 'RUNNING' | 'COMPLETE' | 'FAILED';
  stage: string;
  report: FullBenchmarkReport | null;
}

const API_BASE = '/api/v1';

async function fetchJson<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, init);
  if (!response.ok) {
    const text = await response.text();
    throw new Error(`API ${response.status}: ${text || response.statusText}`);
  }
  return (await response.json()) as T;
}

export const searchApi = {
  getCatalogSummary(signal?: AbortSignal): Promise<CatalogSummary> {
    return fetchJson<CatalogSummary>(`${API_BASE}/catalog/summary`, { signal });
  },

  searchLinear(
    q: string,
    limit: number,
    userId: string,
    sessionId: string,
    signal?: AbortSignal,
  ): Promise<SearchResponse> {
    const params = new URLSearchParams({ q, limit: String(limit), userId, sessionId });
    return fetchJson<SearchResponse>(`${API_BASE}/search/linear?${params.toString()}`, { signal });
  },

  searchSmart(
    q: string,
    limit: number,
    userId: string,
    sessionId: string,
    signal?: AbortSignal,
  ): Promise<SearchResponse> {
    const params = new URLSearchParams({
      q,
      limit: String(limit),
      userId,
      sessionId,
      incremental: 'true',
    });
    return fetchJson<SearchResponse>(`${API_BASE}/search/smart?${params.toString()}`, { signal });
  },

  searchCompare(
    q: string,
    limit: number,
    userId: string,
    sessionId: string,
    signal?: AbortSignal,
  ): Promise<CompareSearchResponse> {
    const params = new URLSearchParams({
      q,
      limit: String(limit),
      userId,
      sessionId,
      incremental: 'true',
    });
    return fetchJson<CompareSearchResponse>(`${API_BASE}/search/compare?${params.toString()}`, { signal });
  },

  recordSelection(payload: SelectionRequest): Promise<SelectionResponse> {
    return fetchJson<SelectionResponse>(`${API_BASE}/search/selection`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
    });
  },

  getUserProfile(userId: string, signal?: AbortSignal): Promise<UserProfileSummary> {
    return fetchJson<UserProfileSummary>(`${API_BASE}/users/${encodeURIComponent(userId)}/profile`, {
      signal,
    });
  },

  getMetricsSnapshot(sessionId?: string, signal?: AbortSignal): Promise<MetricsSnapshot> {
    const query = sessionId ? `?sessionId=${encodeURIComponent(sessionId)}` : '';
    return fetchJson<MetricsSnapshot>(`${API_BASE}/metrics/snapshot${query}`, { signal });
  },

  resetMetrics(sessionId?: string): Promise<{ reset: boolean }> {
    const query = sessionId ? `?sessionId=${encodeURIComponent(sessionId)}` : '';
    return fetchJson<{ reset: boolean }>(`${API_BASE}/metrics/reset${query}`, { method: 'POST' });
  },

  getLatestBenchmarks(signal?: AbortSignal): Promise<FullBenchmarkReport> {
    return fetchJson<FullBenchmarkReport>(`${API_BASE}/benchmarks/latest`, { signal });
  },

  startBenchmark(): Promise<BenchmarkStatus> {
    return fetchJson(`${API_BASE}/benchmarks/jobs`, { method: 'POST', signal: AbortSignal.timeout(30000) });
  },

  getBenchmarkStatus(): Promise<BenchmarkStatus> {
    return fetchJson(`${API_BASE}/benchmarks/jobs/current`, { signal: AbortSignal.timeout(15000) });
  },

  runBenchmarks(include100k = false): Promise<FullBenchmarkReport> {
    return fetchJson<FullBenchmarkReport>(
      `${API_BASE}/benchmarks/run?include100k=${include100k ? 'true' : 'false'}`,
      { method: 'POST' },
    );
  },
};

export function formatNanos(nanos: number): string {
  if (!Number.isFinite(nanos) || nanos <= 0) return '0.00 ms';
  if (nanos < 1000) return `${Math.round(nanos)} ns`;
  if (nanos < 1_000_000) return `${(nanos / 1000).toFixed(1)} µs`;
  return `${(nanos / 1_000_000).toFixed(2)} ms`;
}

export function formatBytes(bytes: number): string {
  if (!bytes || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}
