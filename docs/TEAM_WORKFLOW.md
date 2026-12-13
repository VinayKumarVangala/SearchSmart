# SearchSmart — Team Workflow & Sequential PR Guide

## Team Ownership & Merge Order

All feature branches start from the latest `main` and merge strictly in order:

| Order | Member | Branch | Package | Owned Scope |
|---|---|---|---|---|
| 1 | **Malyala Karthik** | `feature/karthik-search-foundation` | `SearchSmart_Karthik_Package.zip` | Backend scaffold, shared DTO/model contracts, 12,000-term synthetic generator, singleton `SearchDataStore`, `LinearSearchEngine`, `TrieIndex`, `IncrementalTrieNavigator`, `SmartSearchEngine` SPI, `MetricsCollector`, core `/api/v1` controller, foundation tests & docs |
| 2 | **Rahul** | `feature/rahul-smart-intelligence` | `SearchSmart_Rahul_Package.zip` | `com.searchsmart.service.intelligence.*`: shared popularity+trending map, user profiles/history, weighted relationship graph, Top-K ranking, user/profileVersion-safe LRU cache, typo fallback, intent/budget completion, `SmartSearchIntelligenceImpl`, intelligence tests & docs |
| 3 | **Vinay Kumar** | `feature/vinay-ui-benchmark-integration` | `SearchSmart_Vinay_Package.zip` | `com.searchsmart.benchmark.*`, React + TypeScript + Vite `frontend/`, dual layouts (2/3+1/3 and side-by-side comparison), full-screen toggle, live metrics & benchmark/relevance dashboard, frontend tests, `scripts/`, `results/`, final README & integration |

## Why Zero Merge Conflicts Occur
Member 1 defines the `SmartSearchIntelligence` SPI interface with a `@ConditionalOnMissingBean(name = "smartSearchIntelligenceImpl")` foundation fallback. Member 2 adds `@Service("smartSearchIntelligenceImpl")` inside `com.searchsmart.service.intelligence` without touching any Member 1 file. Member 3 adds `com.searchsmart.benchmark`, `frontend/`, `scripts/`, `results/`, and final docs without touching Member 1 or Member 2 classes.

## Exact Git Commands per Member

### 1. Malyala Karthik (First PR)
```bash
git checkout main
git pull origin main
git checkout -b feature/karthik-search-foundation
# Copy only files listed in SearchSmart_Karthik_Package.zip manifest
cd backend && mvn clean test && cd ..
git status
git add <karthik-owned-paths>
git commit -m "chore: scaffold SearchSmart backend contracts"
git push -u origin feature/karthik-search-foundation
# Open PR against main and merge after CI/review passes
```

### 2. Rahul (Second PR — after Karthik merges)
```bash
git checkout main
git pull origin main
git checkout -b feature/rahul-smart-intelligence
# Copy only files listed in SearchSmart_Rahul_Package.zip manifest
cd backend && mvn clean test && cd ..
git status
git add <rahul-owned-paths>
git commit -m "feat(intelligence): add smart ranking, graph, cache, typo, and intent services"
git push -u origin feature/rahul-smart-intelligence
# Open PR against main and merge after CI/review passes
```

### 3. Vinay Kumar (Third PR — after Karthik and Rahul merge)
```bash
git checkout main
git pull origin main
git checkout -b feature/vinay-ui-benchmark-integration
# Copy only files listed in SearchSmart_Vinay_Package.zip manifest
cd backend && mvn clean test && cd ..
cd frontend && npm install && npm test && npm run build && cd ..
git status
git add <vinay-owned-paths>
git commit -m "feat(ui): add dual-layout frontend, live dashboard, and benchmark suite"
git push -u origin feature/vinay-ui-benchmark-integration
# Open final PR against main and run clean-clone verification
```
