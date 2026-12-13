# Member 1 — Malyala Karthik: Search Foundation

**Branch:** `feature/karthik-search-foundation`  
**Execution order:** First PR  
**Package:** `SearchSmart_Karthik_Package.zip`

## Objective
Implement the reusable foundation that both engines and all later features depend on.

## Owned work
- Java/Spring Boot backend skeleton and common package conventions.
- Canonical `Product`, `SearchTerm`, `SearchRequest`, `SearchResponse`, `SearchMetrics` and `SearchEngine` contracts.
- Deterministic dataset generation with at least 10,000 unique searchable terms.
- One application-scoped shared `SearchDataStore`; shared product and term lookup maps.
- Naive `LinearSearchEngine`: linear scan, `startsWith`, dictionary order, first K.
- Trie index and optimised exact-prefix retrieval foundation.
- Product, brand, category, alias and multi-word phrase indexing.
- Incremental Trie traversal state and backspace/reset behaviour.
- Base REST API contracts and health/catalog/linear/smart-foundation/compare endpoint skeletons.
- Unit tests and foundation documentation.

## Do not implement
- Ranking weights, graph scoring, personalisation, popularity/trending logic, LRU cache or typo correction. Rahul owns these.
- React UI, dashboard and benchmark visualisation. Vinay owns these.
- Do not create duplicate catalogue/term stores for later members.

## Required invariants
1. Dictionary and Trie are built once at startup.
2. Linear and Trie exact-prefix retrieval return equivalent candidate sets before ranking.
3. The naive engine does not call the Trie or smart services.
4. Multi-word terms work, including spaces.
5. Shared structures are injected services, not request-local rebuilds.
6. All data generation is deterministic and the unique normalised term count is at least 10,000.

## Tests
- Trie insert, duplicate, prefix hit/miss, phrase, empty input and case normalisation.
- Linear scan order and limit.
- Retrieval equivalence across a deterministic query corpus.
- Dataset unique-term validation.
- Incremental traversal for append, backspace, paste and reset.
- API DTO validation and base endpoint smoke tests.

## Git workflow
```bash
git checkout main
git pull origin main
git checkout -b feature/karthik-search-foundation
# Copy only manifest-listed Karthik package files.
git status
# Run backend tests and build.
git add <Karthik-owned-paths>
git commit -m "chore: scaffold SearchSmart backend contracts"
git commit -m "feat(data): add shared catalogue and 10k search dictionary"
git commit -m "feat(search): implement linear prefix search"
git commit -m "feat(trie): implement phrase-aware Trie retrieval"
git commit -m "test(search): verify retrieval equivalence and incremental traversal"
git push -u origin feature/karthik-search-foundation
```
Create a PR to `main`. Do not stage other members' files. Update both your package `CHANGELOG.md` and central `docs/CHANGELOG.md`.

## PR acceptance checklist
- [ ] No unrelated files deleted or overwritten.
- [ ] Build and tests pass.
- [ ] 10,000+ unique searchable terms verified.
- [ ] Linear/Trie exact-prefix equivalence passes.
- [ ] Shared contracts documented for Rahul and Vinay.
- [ ] Changelog updated with actual commits and test results.
