package com.searchsmart.benchmark;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BenchmarkRunnerTest {

    @Autowired
    private BenchmarkRunner benchmarkRunner;

    @Test
    void runsFairRetrievalScalingEndToEndAndRelevanceSuiteAndExportsArtifacts() throws Exception {
        BenchmarkRunner.FullBenchmarkReport report =
                benchmarkRunner.runFullSuite(new int[]{1000, 5000, 10000, 25000, 50000, 100000}, 2, 4);

        assertThat(report.retrievalScaling()).hasSize(6);
        assertThat(report.retrievalScaling()).allMatch(BenchmarkRunner.ScalingRow::candidateSetsIdentical);
        assertThat(report.retrievalScaling().get(2).actualUniqueTerms()).isGreaterThanOrEqualTo(10_000);
        assertThat(report.retrievalScaling().get(5).actualUniqueTerms()).isGreaterThanOrEqualTo(100_000);

        assertThat(report.endToEnd()).hasSize(3);
        assertThat(report.relevance().labelledQueryCount()).isGreaterThanOrEqualTo(5);
        assertThat(report.relevance().smartAvgPrecisionAt5()).isBetween(0.0, 1.0);
        assertThat(report.relevance().smartAvgNdcgAt5()).isBetween(0.0, 1.0);

        // Export real measured benchmark results to workspace results/ folder
        Path resultsDir = Path.of("..", "results").toAbsolutePath().normalize();
        benchmarkRunner.exportReportFiles(report, resultsDir);
        assertThat(Files.exists(resultsDir.resolve("benchmark-results.json"))).isTrue();
        assertThat(Files.exists(resultsDir.resolve("retrieval-scaling.csv"))).isTrue();
        assertThat(Files.exists(resultsDir.resolve("relevance-evaluation.json"))).isTrue();
    }
}
