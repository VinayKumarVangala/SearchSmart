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

    private final BenchmarkJobs jobs;

    public BenchmarkController(BenchmarkRunner benchmarkRunner, BenchmarkJobs jobs) {
        this.benchmarkRunner = benchmarkRunner;
        this.jobs = jobs;
    }

    @GetMapping("/latest")
    public BenchmarkRunner.FullBenchmarkReport latest() {
        return jobs.latest();
    }

    @PostMapping("/run")
    public BenchmarkRunner.FullBenchmarkReport runBenchmarks(
            @RequestParam(defaultValue = "true") boolean include100k
    ) {
        return jobs.runBlocking(include100k);
    }

    @PostMapping("/jobs")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public BenchmarkJobs.Status start() {
        return jobs.start();
    }

    @GetMapping("/jobs/current")
    public BenchmarkJobs.Status status() {
        return jobs.current();
    }

    @GetMapping("/relevance")
    public BenchmarkRunner.RelevanceReport relevance() {
        return benchmarkRunner.evaluateRelevance();
    }
}
