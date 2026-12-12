# SearchSmart — REST API Contract (`/api/v1`)

Base URL (local dev): `http://localhost:8080/api/v1`

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Service readiness and loaded unique term count |
| `GET` | `/catalog/summary` | Product count, unique term count (`>= 10,000`), build timings, Trie node count, memory estimate |
| `GET` | `/catalog/search-terms?page=0&size=25` | Paginated dictionary inspector (`size <= 100`) |
| `GET` | `/search/linear?q=&limit=8&userId=&sessionId=` | Naive linear prefix scan in alphabetical dictionary order |
| `GET` | `/search/smart?q=&limit=8&userId=&sessionId=&incremental=true` | Optimised Trie retrieval + smart intelligence pipeline |
| `GET` | `/search/compare?q=&limit=8&userId=&sessionId=&incremental=true` | Executes both engines on identical inputs and returns side-by-side results + comparison summary |
| `POST` | `/search/selection` | Records user suggestion or parameter selection; updates shared stats & user profile |
| `GET` | `/users/{userId}/profile` | Returns safe projection of user history, preferences, and `profileVersion` |
| `GET` | `/metrics/snapshot` | Live per-engine latency (avg/median/P95), throughput, work counters, cache hit rate, trending & popular lists |
| `POST` | `/metrics/reset` | Resets live dashboard counters for a controlled demo |

## Query Parameters & Validation
- `q`: required string.
- `limit`: integer in `[1, 20]` (default `8`). Out-of-range values return HTTP `400 Bad Request`.
- `userId`: optional string (defaults to `anonymous`).
- `sessionId`: optional string enabling stateful incremental Trie traversal.

## Uniform `SearchResponse` Shape
```json
{
  "engine": "SMART",
  "query": "wireless h",
  "normalizedQuery": "wireless h",
  "userId": "anonymous",
  "suggestions": [],
  "relatedSuggestions": [],
  "typoSuggestions": [],
  "parameterSuggestions": [],
  "flexibleParameterSuggestions": [],
  "detectedIntent": null,
  "metrics": {
    "latencyNanos": 142300,
    "retrievalNanos": 41200,
    "intelligenceNanos": 98500,
    "candidateCount": 14,
    "returnedCount": 5,
    "termsScanned": 0,
    "trieNodesVisited": 84,
    "cacheHit": false,
    "incrementalHit": true,
    "incrementalCharsReused": 9,
    "typoFallbackUsed": false
  },
  "rankingNote": "..."
}
```
- `suggestions`: exact-prefix matches only (hard filter).
- `relatedSuggestions`: graph-connected non-prefix products, strictly separated.
- `typoSuggestions`: Edit Distance corrections, only populated when exact results are insufficient.
- `parameterSuggestions`: strict numeric-prefix budget completions.
- `flexibleParameterSuggestions`: nearby non-prefix budget alternatives.
