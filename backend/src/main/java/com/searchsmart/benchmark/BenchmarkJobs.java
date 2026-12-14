package com.searchsmart.benchmark;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BenchmarkJobs {
    private static final Logger log = LoggerFactory.getLogger(BenchmarkJobs.class);
    private final BenchmarkRunner runner;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile Status status = new Status("IDLE", "", null);
    private volatile BenchmarkRunner.FullBenchmarkReport latest;
    private CompletableFuture<BenchmarkRunner.FullBenchmarkReport> active;

    public record Status(String state, String stage, BenchmarkRunner.FullBenchmarkReport report) {}

    public BenchmarkJobs(BenchmarkRunner runner) {
        this.runner = runner;
    }

    public synchronized Status start() {
        submit(true);
        return status;
    }

    public Status current() {
        return status;
    }

    public BenchmarkRunner.FullBenchmarkReport latest() {
        var report = latest;
        if (report == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No completed benchmark report");
        }
        return report;
    }

    public BenchmarkRunner.FullBenchmarkReport runBlocking(boolean include100k) {
        return submit(include100k).join();
    }

    private synchronized CompletableFuture<BenchmarkRunner.FullBenchmarkReport> submit(boolean include100k) {
        if (active != null && !active.isDone()) {
            if (!include100k || fullRun) {
                return active;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A smaller suite is running");
        }
        fullRun = include100k;
        int[] sizes = include100k
                ? new int[]{1000, 5000, 10000, 25000, 50000, 100000}
                : new int[]{1000, 5000, 10000, 25000, 50000};
        status = new Status("RUNNING", "Starting benchmark", null);
        active = CompletableFuture.supplyAsync(() -> execute(sizes), worker);
        return active;
    }

    private boolean fullRun;

    private BenchmarkRunner.FullBenchmarkReport execute(int[] sizes) {
        try {
            var report = runner.runFullSuite(sizes, 5, 12, stage -> {
                log.info("Benchmark stage: {}", stage);
                status = new Status("RUNNING", stage, null);
            }, true);
            latest = report;
            status = new Status("COMPLETE", "Benchmark complete", report);
            log.info("Benchmark completed with {} retrieval rows", report.retrievalScaling().size());
            return report;
        } catch (RuntimeException | Error failure) {
            status = new Status("FAILED", "Benchmark failed. Check the server logs and retry.", null);
            log.error("Benchmark suite failed", failure);
            throw failure;
        }
    }

    @PreDestroy
    void stop() {
        worker.shutdownNow();
    }
}
