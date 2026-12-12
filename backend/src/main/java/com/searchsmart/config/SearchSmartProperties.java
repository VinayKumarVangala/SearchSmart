package com.searchsmart.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "searchsmart")
public class SearchSmartProperties {

    private final Dataset dataset = new Dataset();
    private final Search search = new Search();
    private final Ranking ranking = new Ranking();
    private final Cache cache = new Cache();
    private final Typo typo = new Typo();
    private final Trending trending = new Trending();
    private final Cors cors = new Cors();

    public Dataset getDataset() {
        return dataset;
    }

    public Search getSearch() {
        return search;
    }

    public Ranking getRanking() {
        return ranking;
    }

    public Cache getCache() {
        return cache;
    }

    public Typo getTypo() {
        return typo;
    }

    public Trending getTrending() {
        return trending;
    }

    public Cors getCors() {
        return cors;
    }

    public static class Dataset {
        private long seed = 20260412L;
        private int targetUniqueTerms = 12000;
        private boolean exportSnapshotOnStartup = false;

        public long getSeed() {
            return seed;
        }

        public void setSeed(long seed) {
            this.seed = seed;
        }

        public int getTargetUniqueTerms() {
            return targetUniqueTerms;
        }

        public void setTargetUniqueTerms(int targetUniqueTerms) {
            this.targetUniqueTerms = targetUniqueTerms;
        }

        public boolean isExportSnapshotOnStartup() {
            return exportSnapshotOnStartup;
        }

        public void setExportSnapshotOnStartup(boolean exportSnapshotOnStartup) {
            this.exportSnapshotOnStartup = exportSnapshotOnStartup;
        }
    }

    public static class Search {
        private int defaultLimit = 8;
        private int maxLimit = 20;
        private String defaultUserId = "anonymous";
        private int maxIncrementalSessions = 500;

        public int getDefaultLimit() {
            return defaultLimit;
        }

        public void setDefaultLimit(int defaultLimit) {
            this.defaultLimit = defaultLimit;
        }

        public int getMaxLimit() {
            return maxLimit;
        }

        public void setMaxLimit(int maxLimit) {
            this.maxLimit = maxLimit;
        }

        public String getDefaultUserId() {
            return defaultUserId;
        }

        public void setDefaultUserId(String defaultUserId) {
            this.defaultUserId = defaultUserId;
        }

        public int getMaxIncrementalSessions() {
            return maxIncrementalSessions;
        }

        public void setMaxIncrementalSessions(int maxIncrementalSessions) {
            this.maxIncrementalSessions = maxIncrementalSessions;
        }
    }

    public static class Ranking {
        private double prefixWeight = 0.40;
        private double graphWeight = 0.25;
        private double historyWeight = 0.20;
        private double frequencyWeight = 0.15;

        public double getPrefixWeight() {
            return prefixWeight;
        }

        public void setPrefixWeight(double prefixWeight) {
            this.prefixWeight = prefixWeight;
        }

        public double getGraphWeight() {
            return graphWeight;
        }

        public void setGraphWeight(double graphWeight) {
            this.graphWeight = graphWeight;
        }

        public double getHistoryWeight() {
            return historyWeight;
        }

        public void setHistoryWeight(double historyWeight) {
            this.historyWeight = historyWeight;
        }

        public double getFrequencyWeight() {
            return frequencyWeight;
        }

        public void setFrequencyWeight(double frequencyWeight) {
            this.frequencyWeight = frequencyWeight;
        }
    }

    public static class Cache {
        private int maxEntries = 1000;
        private long ttlSeconds = 300L;

        public int getMaxEntries() {
            return maxEntries;
        }

        public void setMaxEntries(int maxEntries) {
            this.maxEntries = maxEntries;
        }

        public long getTtlSeconds() {
            return ttlSeconds;
        }

        public void setTtlSeconds(long ttlSeconds) {
            this.ttlSeconds = ttlSeconds;
        }
    }

    public static class Typo {
        private int triggerThreshold = 3;
        private int maxEditDistance = 2;
        private int maxSuggestions = 5;

        public int getTriggerThreshold() {
            return triggerThreshold;
        }

        public void setTriggerThreshold(int triggerThreshold) {
            this.triggerThreshold = triggerThreshold;
        }

        public int getMaxEditDistance() {
            return maxEditDistance;
        }

        public void setMaxEditDistance(int maxEditDistance) {
            this.maxEditDistance = maxEditDistance;
        }

        public int getMaxSuggestions() {
            return maxSuggestions;
        }

        public void setMaxSuggestions(int maxSuggestions) {
            this.maxSuggestions = maxSuggestions;
        }
    }

    public static class Trending {
        private int recentWindowMinutes = 60;

        public int getRecentWindowMinutes() {
            return recentWindowMinutes;
        }

        public void setRecentWindowMinutes(int recentWindowMinutes) {
            this.recentWindowMinutes = recentWindowMinutes;
        }
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://127.0.0.1:5173");

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }
}
