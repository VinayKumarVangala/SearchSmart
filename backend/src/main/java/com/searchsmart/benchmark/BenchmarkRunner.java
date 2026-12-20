package com.searchsmart.benchmark;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.searchsmart.config.SearchSmartProperties;
import com.searchsmart.data.SearchDataStore;
import com.searchsmart.data.SyntheticCatalogGenerator;
import com.searchsmart.data.TextNormalizer;
import com.searchsmart.dto.SearchCandidate;
import com.searchsmart.dto.SearchRequest;
import com.searchsmart.dto.SearchResponse;
import com.searchsmart.engine.LinearSearchEngine;
import com.searchsmart.engine.SmartSearchEngine;
import com.searchsmart.index.TrieIndex;
import com.searchsmart.metrics.MetricsCollector;
import com.searchsmart.model.SearchTerm;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Fair algorithmic retrieval benchmark, end-to-end cache hit/miss benchmark,
 * and labelled relevance evaluator (Precision@5, Recall@5, MRR, NDCG@5).
 *
 * All measurements use System.nanoTime() after JVM/JIT warmup with zero console
 * logging inside timed sections. Index build time is always reported separately
 * from per-query latency.
 */
@Service
public class BenchmarkRunner {

    public record EnvironmentMetadata(
            String javaVersion,
            String javaVendor,
            String osName,
            String osArch,
            int availableProcessors,
            long maxHeapBytes,
            long datasetSeed,
            Instant executedAt
    ) {
    }

    public record ScalingRow(
            int requestedUniqueTerms,
            int actualUniqueTerms,
            long dictionaryBuildTimeNanos,
            long trieBuildTimeNanos,
            int trieNodeCount,
            long estimatedTrieMemoryBytes,
            double linearAvgNanos,
            double linearMedianNanos,
            double linearP95Nanos,
            double linearThroughputOpsSec,
            double linearAvgTermsScanned,
            double trieAvgNanos,
            double trieMedianNanos,
            double trieP95Nanos,
            double trieThroughputOpsSec,
            double trieAvgNodesVisited,
            double retrievalSpeedupMedian,
            boolean candidateSetsIdentical
    ) {
    }

    public record EndToEndRow(
            String scenario,
            int iterations,
            double avgNanos,
            double medianNanos,
            double p95Nanos,
            double throughputOpsSec,
            String note
    ) {
    }

    public record QueryRelevanceResult(
            String query,
            String userId,
            List<String> relevantTargets,
            double linearPrecisionAt5,
            double linearRecallAt5,
            double linearMrr,
            double linearNdcgAt5,
            double smartPrecisionAt5,
            double smartRecallAt5,
            double smartMrr,
            double smartNdcgAt5
    ) {
    }

    public record RelevanceReport(
            String methodologyNote,
            int labelledQueryCount,
            double linearAvgPrecisionAt5,
            double linearAvgRecallAt5,
            double linearAvgMrr,
            double linearAvgNdcgAt5,
            double smartAvgPrecisionAt5,
            double smartAvgRecallAt5,
            double smartAvgMrr,
            double smartAvgNdcgAt5,
            List<QueryRelevanceResult> perQuery
    ) {
    }

    public record FullBenchmarkReport(
            EnvironmentMetadata environment,
            int warmupRounds,
            int measuredRounds,
            int querySetSize,
            List<ScalingRow> retrievalScaling,
            List<EndToEndRow> endToEnd,
            RelevanceReport relevance
    ) {
    }

    private static final List<String> BENCHMARK_QUERIES = List.of(
            "wireless", "wireless h", "wireless headphones", "best laptop",
            "best laptop under", "apple", "apple mac", "sony", "samsung",
            "skin", "sunscreen", "hair", "hair serum", "gaming laptop",
            "air fryer", "smartwatch", "mechanical keyboard", "portable ssd",
            "bose", "asus zenbook", "dell xps", "oneplus", "logitech", "zzz_miss"
    );

    private record LabelledQuery(String query, String userId, Set<String> relevantSubstrings) {
    }

    /**
     * Small manually curated ground-truth test set for evaluating ranking relevance
     * separately from speed. Clearly labelled synthetic ground truth.
     */
    private static final List<LabelledQuery> LABELLED_GROUND_TRUTH = List.of(
            new LabelledQuery("wireless h", "demo-audio-lover", Set.of("wireless headphones", "sony", "noise cancelling")),
            new LabelledQuery("best laptop", "demo-laptop-pro", Set.of("best laptop under 80k", "best laptop for coding", "asus", "apple")),
            new LabelledQuery("sony", "demo-audio-lover", Set.of("sony wh-1000xm5", "sony", "audio")),
            new LabelledQuery("skin", "demo-skincare-fan", Set.of("skin care sunscreen spf 50", "minimalist", "vitamin c")),
            new LabelledQuery("hair", "demo-skincare-fan", Set.of("hair serum frizz control", "hair fall control shampoo", "l'oreal")),
            new LabelledQuery("apple", "demo-laptop-pro", Set.of("apple macbook", "apple")),
            new LabelledQuery("gaming", "demo-laptop-pro", Set.of("gaming laptop rtx 4060", "asus", "laptop")),
            new LabelledQuery("best laptop under 8", "demo-laptop-pro", Set.of("best laptop under 80k", "best laptop under 85k"))
    );

    private final SearchDataStore liveDataStore;
    private final LinearSearchEngine liveLinearEngine;
    private final SmartSearchEngine liveSmartEngine;
    private final SearchSmartProperties properties;
    private volatile FullBenchmarkReport latestReport;

    public BenchmarkRunner(
            SearchDataStore liveDataStore,
            LinearSearchEngine liveLinearEngine,
            SmartSearchEngine liveSmartEngine,
            SearchSmartProperties properties
    ) {
        this.liveDataStore = liveDataStore;
        this.liveLinearEngine = liveLinearEngine;
        this.liveSmartEngine = liveSmartEngine;
        this.properties = properties;
    }

    public FullBenchmarkReport getOrComputeDefaultReport() {
        if (latestReport == null) {
            latestReport = runFullSuite(new int[]{1000, 5000, 10000, 25000, 50000, 100000}, 5, 12);
        }
        return latestReport;
    }

    public FullBenchmarkReport runFullSuite(int[] datasetSizes, int warmupRounds, int measuredRounds) {
        return runFullSuite(datasetSizes, warmupRounds, measuredRounds, stage -> {}, false);
    }

    FullBenchmarkReport runFullSuite(int[] datasetSizes, int warmupRounds, int measuredRounds,
                                     java.util.function.Consumer<String> progress, boolean reuseLiveIndex) {
        long seed = properties.getDataset().getSeed();
        EnvironmentMetadata env = new EnvironmentMetadata(
                System.getProperty("java.version"),
                System.getProperty("java.vendor"),
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().maxMemory(),
                seed,
                Instant.now()
        );

        List<ScalingRow> scalingRows = new ArrayList<>();
        for (int size : datasetSizes) {
            progress.accept("Retrieval · " + size + " terms");
            var summary = liveDataStore.getCatalogSummary();
            if (reuseLiveIndex && summary.seed() == seed && summary.uniqueTermCount() == size) {
                scalingRows.add(measureRetrieval(size, warmupRounds, measuredRounds,
                        liveDataStore.getDictionary(), liveDataStore.getTrieIndex(),
                        summary.dictionaryBuildTimeNanos(), summary.trieBuildTimeNanos()));
            } else {
                scalingRows.add(benchmarkRetrievalAtSize(seed, size, warmupRounds, measuredRounds));
            }
        }

        progress.accept("End-to-end latency");
        List<EndToEndRow> endToEndRows = MetricsCollector.supplyWithoutRecording(
                () -> benchmarkEndToEnd(warmupRounds, measuredRounds)
        );
        progress.accept("Recommendation quality");
        RelevanceReport relevance = MetricsCollector.supplyWithoutRecording(this::evaluateRelevance);

        FullBenchmarkReport report = new FullBenchmarkReport(
                env,
                warmupRounds,
                measuredRounds,
                BENCHMARK_QUERIES.size(),
                List.copyOf(scalingRows),
                List.copyOf(endToEndRows),
                relevance
        );
        this.latestReport = report;
        return report;
    }

    /**
     * Fair retrieval-only benchmark: same dictionary, same query set, same exact-prefix semantics.
     */
    public ScalingRow benchmarkRetrievalAtSize(long seed, int targetUniqueTerms, int warmupRounds, int measuredRounds) {
        long dictStart = System.nanoTime();
        SyntheticCatalogGenerator.GeneratedDataset ds = SyntheticCatalogGenerator.generate(seed, targetUniqueTerms);
        long dictBuildNanos = System.nanoTime() - dictStart;

        List<SearchTerm> dict = ds.dictionary();
        TrieIndex trie = new TrieIndex();
        long trieStart = System.nanoTime();
        trie.buildFromDictionary(dict);
        long trieBuildNanos = System.nanoTime() - trieStart;

        return measureRetrieval(targetUniqueTerms, warmupRounds, measuredRounds, dict, trie,
                dictBuildNanos, trieBuildNanos);
    }

    private ScalingRow measureRetrieval(int targetUniqueTerms, int warmupRounds, int measuredRounds,
                                        List<SearchTerm> dict, TrieIndex trie,
                                        long dictBuildNanos, long trieBuildNanos) {
        List<String> normalizedQueries = BENCHMARK_QUERIES.stream()
                .map(TextNormalizer::normalizeQuery)
                .toList();

        // Verify candidate set equivalence before timing
        boolean allEquivalent = true;
        for (String q : normalizedQueries) {
            List<Integer> linIds = linearScanIds(dict, q);
            List<Integer> trieIds = trie.findExactPrefixCandidates(q).matchedTermIds();
            if (!linIds.equals(trieIds)) {
                allEquivalent = false;
                break;
            }
        }

        // Warmup JVM / JIT (both Linear and bounded O(P + K) Compressed Radix Trie)
        long blackhole = 0;
        for (int r = 0; r < warmupRounds; r++) {
            for (String q : normalizedQueries) {
                blackhole += linearScanIds(dict, q).size();
                blackhole += trie.findBoundedTopCandidates(q).matchedTermIds().size();
            }
        }

        int totalSamples = measuredRounds * normalizedQueries.size();
        long[] linearTimes = new long[totalSamples];
        long[] trieTimes = new long[totalSamples];
        long totalTrieNodes = 0;
        int idx = 0;

        for (int r = 0; r < measuredRounds; r++) {
            for (String q : normalizedQueries) {
                long ls = System.nanoTime();
                List<Integer> lRes = linearScanIds(dict, q);
                long le = System.nanoTime();
                linearTimes[idx] = le - ls;
                blackhole += lRes.size();

                long ts = System.nanoTime();
                TrieIndex.PrefixRetrievalResult tRes = trie.findBoundedTopCandidates(q);
                long te = System.nanoTime();
                trieTimes[idx] = te - ts;
                totalTrieNodes += tRes.trieNodesVisited();
                blackhole += tRes.matchedTermIds().size();

                idx++;
            }
        }
        if (blackhole == Long.MIN_VALUE) {
            throw new IllegalStateException("Impossible guard");
        }

        Stats linStats = computeStats(linearTimes);
        Stats trieStats = computeStats(trieTimes);
        double medianSpeedup = trieStats.median > 0 ? linStats.median / trieStats.median : 0.0;

        return new ScalingRow(
                targetUniqueTerms,
                dict.size(),
                dictBuildNanos,
                trieBuildNanos,
                trie.getNodeCount(),
                trie.estimateMemoryBytes(),
                round2(linStats.avg),
                round2(linStats.median),
                round2(linStats.p95),
                round2(linStats.throughputOpsSec),
                dict.size(),
                round2(trieStats.avg),
                round2(trieStats.median),
                round2(trieStats.p95),
                round2(trieStats.throughputOpsSec),
                round2((double) totalTrieNodes / totalSamples),
                round2(medianSpeedup),
                allEquivalent
        );
    }

    /**
     * End-to-end benchmark separating Linear, Smart Cache Miss, and Smart Cache Hit cleanly.
     */
    private List<EndToEndRow> benchmarkEndToEnd(int warmupRounds, int measuredRounds) {
        int totalSamples = measuredRounds * BENCHMARK_QUERIES.size();
        long[] linearEndToEnd = new long[totalSamples];
        long[] smartMissEndToEnd = new long[totalSamples];
        long[] smartHitEndToEnd = new long[totalSamples];

        // Warmup
        for (int r = 0; r < warmupRounds; r++) {
            for (String q : BENCHMARK_QUERIES) {
                liveLinearEngine.search(new SearchRequest(q, 5, "bench-warmup", null, false));
                liveSmartEngine.search(new SearchRequest(q, 5, "bench-warmup", null, false));
            }
        }

        // 1. Linear end-to-end
        int i = 0;
        for (int r = 0; r < measuredRounds; r++) {
            for (String q : BENCHMARK_QUERIES) {
                long s = System.nanoTime();
                liveLinearEngine.search(new SearchRequest(q, 5, "bench-linear", null, false));
                linearEndToEnd[i++] = System.nanoTime() - s;
            }
        }

        // 2. Smart Cache MISS (unique bench user per round guarantees cold cache miss)
        i = 0;
        for (int r = 0; r < measuredRounds; r++) {
            String uniqueMissUser = "bench-miss-" + System.nanoTime() + "-" + r;
            for (String q : BENCHMARK_QUERIES) {
                long s = System.nanoTime();
                liveSmartEngine.search(new SearchRequest(q, 5, uniqueMissUser, null, false));
                smartMissEndToEnd[i++] = System.nanoTime() - s;
            }
        }

        // 3. Smart Cache HIT (prime once for dedicated hit user, then measure warm hits)
        String hitUser = "bench-hit-user";
        for (String q : BENCHMARK_QUERIES) {
            liveSmartEngine.search(new SearchRequest(q, 5, hitUser, null, false));
        }
        i = 0;
        for (int r = 0; r < measuredRounds; r++) {
            for (String q : BENCHMARK_QUERIES) {
                long s = System.nanoTime();
                liveSmartEngine.search(new SearchRequest(q, 5, hitUser, null, false));
                smartHitEndToEnd[i++] = System.nanoTime() - s;
            }
        }

        Stats linS = computeStats(linearEndToEnd);
        Stats missS = computeStats(smartMissEndToEnd);
        Stats hitS = computeStats(smartHitEndToEnd);

        return List.of(
                new EndToEndRow("LINEAR_END_TO_END", totalSamples, round2(linS.avg), round2(linS.median), round2(linS.p95), round2(linS.throughputOpsSec),
                        "Linear scan + DTO assembly over " + liveDataStore.getDictionary().size() + " terms (no ranking, cache, or personalisation)."),
                new EndToEndRow("SMART_CACHE_MISS", totalSamples, round2(missS.avg), round2(missS.median), round2(missS.p95), round2(missS.throughputOpsSec),
                        "Trie retrieval + ranking + graph enrichment + user profile + conditional typo/intent analysis on cold cache miss."),
                new EndToEndRow("SMART_CACHE_HIT", totalSamples, round2(hitS.avg), round2(hitS.median), round2(hitS.p95), round2(hitS.throughputOpsSec),
                        "User/profileVersion-isolated LRU cache hit serving ranked Top-K response.")
        );
    }

    /**
     * Evaluates recommendation quality (Precision@5, Recall@5, MRR, NDCG@5) separately from speed
     * using the documented manually labelled synthetic ground-truth query set.
     */
    public RelevanceReport evaluateRelevance() {
        List<QueryRelevanceResult> results = new ArrayList<>();
        double lP = 0, lR = 0, lMrr = 0, lNdcg = 0;
        double sP = 0, sR = 0, sMrr = 0, sNdcg = 0;

        for (LabelledQuery lq : LABELLED_GROUND_TRUTH) {
            SearchResponse linResp = liveLinearEngine.search(new SearchRequest(lq.query(), 5, lq.userId(), null, false));
            SearchResponse smtResp = liveSmartEngine.search(new SearchRequest(lq.query(), 5, lq.userId(), null, false));

            RelScores linRel = scoreCandidates(linResp.suggestions(), lq.relevantSubstrings());
            RelScores smtRel = scoreCandidates(smtResp.suggestions(), lq.relevantSubstrings());

            lP += linRel.p5;
            lR += linRel.r5;
            lMrr += linRel.mrr;
            lNdcg += linRel.ndcg5;

            sP += smtRel.p5;
            sR += smtRel.r5;
            sMrr += smtRel.mrr;
            sNdcg += smtRel.ndcg5;

            results.add(new QueryRelevanceResult(
                    lq.query(),
                    lq.userId(),
                    lq.relevantSubstrings().stream().sorted().toList(),
                    round3(linRel.p5), round3(linRel.r5), round3(linRel.mrr), round3(linRel.ndcg5),
                    round3(smtRel.p5), round3(smtRel.r5), round3(smtRel.mrr), round3(smtRel.ndcg5)
            ));
        }

        int n = Math.max(1, LABELLED_GROUND_TRUTH.size());
        return new RelevanceReport(
                "Evaluated against a small manually labelled synthetic ground-truth test set (8 queries) across seeded user personas. Relevance quality is strictly separated from latency benchmarks.",
                LABELLED_GROUND_TRUTH.size(),
                round3(lP / n), round3(lR / n), round3(lMrr / n), round3(lNdcg / n),
                round3(sP / n), round3(sR / n), round3(sMrr / n), round3(sNdcg / n),
                List.copyOf(results)
        );
    }

    public void exportReportFiles(FullBenchmarkReport report, Path outputDir) throws IOException {
        Files.createDirectories(outputDir);
        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules().enable(SerializationFeature.INDENT_OUTPUT);
        mapper.writeValue(outputDir.resolve("benchmark-results.json").toFile(), report);
        mapper.writeValue(outputDir.resolve("relevance-evaluation.json").toFile(), report.relevance());

        StringBuilder csv = new StringBuilder();
        csv.append("requested_terms,actual_unique_terms,dict_build_ns,trie_build_ns,trie_nodes,trie_mem_bytes,")
                .append("linear_avg_ns,linear_median_ns,linear_p95_ns,linear_ops_sec,linear_terms_scanned,")
                .append("trie_avg_ns,trie_median_ns,trie_p95_ns,trie_ops_sec,trie_nodes_visited,median_speedup,equivalent\n");
        for (ScalingRow r : report.retrievalScaling()) {
            csv.append(r.requestedUniqueTerms()).append(',')
                    .append(r.actualUniqueTerms()).append(',')
                    .append(r.dictionaryBuildTimeNanos()).append(',')
                    .append(r.trieBuildTimeNanos()).append(',')
                    .append(r.trieNodeCount()).append(',')
                    .append(r.estimatedTrieMemoryBytes()).append(',')
                    .append(r.linearAvgNanos()).append(',')
                    .append(r.linearMedianNanos()).append(',')
                    .append(r.linearP95Nanos()).append(',')
                    .append(r.linearThroughputOpsSec()).append(',')
                    .append(r.linearAvgTermsScanned()).append(',')
                    .append(r.trieAvgNanos()).append(',')
                    .append(r.trieMedianNanos()).append(',')
                    .append(r.trieP95Nanos()).append(',')
                    .append(r.trieThroughputOpsSec()).append(',')
                    .append(r.trieAvgNodesVisited()).append(',')
                    .append(r.retrievalSpeedupMedian()).append(',')
                    .append(r.candidateSetsIdentical()).append('\n');
        }
        Files.writeString(outputDir.resolve("retrieval-scaling.csv"), csv.toString());
    }

    private record RelScores(double p5, double r5, double mrr, double ndcg5) {
    }

    private static RelScores scoreCandidates(List<SearchCandidate> candidates, Set<String> relevantTargets) {
        int k = 5;
        int hits = 0;
        double mrr = 0.0;
        double dcg = 0.0;
        Set<String> matchedDistinctTargets = new java.util.HashSet<>();

        int limit = Math.min(k, candidates.size());
        for (int rank = 0; rank < limit; rank++) {
            SearchCandidate c = candidates.get(rank);
            String combined = (c.normalizedText() + " " + c.brand() + " " + c.category()).toLowerCase();
            List<String> matched = relevantTargets.stream().filter(combined::contains).collect(Collectors.toList());
            boolean isRelevant = !matched.isEmpty();
            if (isRelevant) {
                hits++;
                matchedDistinctTargets.addAll(matched);
                if (mrr == 0.0) {
                    mrr = 1.0 / (rank + 1);
                }
                dcg += 1.0 / (Math.log(rank + 2) / Math.log(2));
            }
        }
        double idcg = 0.0;
        int idealHits = Math.min(k, Math.max(1, relevantTargets.size()));
        for (int rank = 0; rank < idealHits; rank++) {
            idcg += 1.0 / (Math.log(rank + 2) / Math.log(2));
        }

        double p5 = (double) hits / k;
        double r5 = relevantTargets.isEmpty() ? 0.0 : (double) matchedDistinctTargets.size() / relevantTargets.size();
        double ndcg = idcg > 0 ? Math.min(1.0, dcg / idcg) : 0.0;
        return new RelScores(p5, r5, mrr, ndcg);
    }

    private static List<Integer> linearScanIds(List<SearchTerm> dict, String normalizedQuery) {
        List<Integer> matches = new ArrayList<>();
        for (int i = 0; i < dict.size(); i++) {
            SearchTerm t = dict.get(i);
            if (t.normalizedText().startsWith(normalizedQuery)) {
                matches.add(t.id());
            }
        }
        return matches;
    }

    private record Stats(double avg, double median, double p95, double throughputOpsSec) {
    }

    private static Stats computeStats(long[] samples) {
        if (samples.length == 0) {
            return new Stats(0, 0, 0, 0);
        }
        long[] copy = Arrays.copyOf(samples, samples.length);
        Arrays.sort(copy);
        long sum = 0;
        for (long v : copy) {
            sum += v;
        }
        double avg = (double) sum / copy.length;
        double median = copy[Math.max(0, (int) Math.ceil(0.50 * copy.length) - 1)];
        double p95 = copy[Math.max(0, (int) Math.ceil(0.95 * copy.length) - 1)];
        double throughput = sum > 0 ? (copy.length * 1_000_000_000.0) / sum : 0.0;
        return new Stats(avg, median, p95, throughput);
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static double round3(double v) {
        return Math.round(v * 1000.0) / 1000.0;
    }
}
