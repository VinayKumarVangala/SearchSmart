import React from 'react';
import { formatNanos } from '../services/api';
import type { SearchResponse } from '../types/search';

interface EngineMetricsStripProps {
  title: string;
  response: SearchResponse | null;
  isSmart: boolean;
}

/**
 * Compact per-engine metrics strip anchored at the bottom of each search panel.
 */
export const EngineMetricsStrip: React.FC<EngineMetricsStripProps> = ({
  title,
  response,
  isSmart,
}) => {
  const m = response?.metrics;
  return (
    <div
      className={`engine-metrics-strip ${isSmart ? 'strip-smart' : 'strip-linear'}`}
      data-testid={`metrics-strip-${isSmart ? 'smart' : 'linear'}`}
    >
      <div className="strip-label">{title}</div>
      <div className="strip-cells">
        <div className="strip-cell">
          <span className="cell-key">End-to-End</span>
          <span className="cell-val">{m ? formatNanos(m.latencyNanos) : '—'}</span>
        </div>
        <div className="strip-cell">
          <span className="cell-key">Retrieval Only</span>
          <span className="cell-val">{m ? formatNanos(m.retrievalNanos) : '—'}</span>
        </div>
        <div className="strip-cell">
          <span className="cell-key">Candidates</span>
          <span className="cell-val">{m ? m.candidateCount : '—'}</span>
        </div>
        {isSmart ? (
          <>
            <div className="strip-cell">
              <span className="cell-key">Trie Nodes</span>
              <span className="cell-val">{m ? m.trieNodesVisited : '—'}</span>
            </div>
            <div className="strip-cell">
              <span className="cell-key">Cache</span>
              <span className={`cell-val ${m?.cacheHit ? 'val-hit' : 'val-miss'}`}>
                {m ? (m.cacheHit ? 'HIT' : 'MISS') : '—'}
              </span>
            </div>
            <div className="strip-cell">
              <span className="cell-key">Incremental</span>
              <span className="cell-val">
                {m ? (m.incrementalHit ? `Reused ${m.incrementalCharsReused}ch` : 'Root') : '—'}
              </span>
            </div>
          </>
        ) : (
          <>
            <div className="strip-cell">
              <span className="cell-key">Terms Scanned</span>
              <span className="cell-val">{m ? m.termsScanned.toLocaleString() : '—'}</span>
            </div>
            <div className="strip-cell">
              <span className="cell-key">Cache</span>
              <span className="cell-val">Disabled (Naive)</span>
            </div>
          </>
        )}
      </div>
    </div>
  );
};
