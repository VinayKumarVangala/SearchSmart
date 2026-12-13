package com.searchsmart.benchmark;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Exposes live benchmark execution, cached scaling results, and labelled relevance
 * evaluation metrics for the frontend benchmark dashboard.
 */
@RestController
@RequestMapping("/api/v1/benchmarks")
public class BenchmarkController {

    private final BenchmarkRunner benchmarkRunner;

    public BenchmarkController(BenchmarkRunner benchmarkRunner) {
        this.benchmarkRunner = benchmarkRunner;
    }

    @GetMapping("/latest")
    public BenchmarkRunner.FullBenchmarkReport latest() {
        return benchmarkRunner.getOrComputeDefaultReport();
    }

    @PostMapping("/run")
    public BenchmarkRunner.FullBenchmarkReport runBenchmarks(
            @RequestParam(defaultValue = "true") boolean include100k
    ) {
        int[] sizes = include100k
                ? new int[]{1000, 5000, 10000, 25000, 50000, 100000}
                : new int[]{1000, 5000, 10000, 25000, 50000};
        return benchmarkRunner.runFullSuite(sizes, 5, 12);
    }

    @GetMapping("/relevance")
    public BenchmarkRunner.RelevanceReport relevance() {
        return benchmarkRunner.evaluateRelevance();
    }
}
