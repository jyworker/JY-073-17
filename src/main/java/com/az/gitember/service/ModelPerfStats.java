package com.az.gitember.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Aggregated performance statistics for a single model configuration,
 * computed from a rolling window of {@link ModelCallRecord} entries.
 */
public class ModelPerfStats {

    private final String modelConfigId;
    private final List<ModelCallRecord> records;
    private final int maxRecords;

    private final AtomicLong totalCalls = new AtomicLong();
    private final AtomicLong totalSuccess = new AtomicLong();
    private final AtomicLong totalFailures = new AtomicLong();

    public ModelPerfStats(String modelConfigId) {
        this(modelConfigId, 200);
    }

    public ModelPerfStats(String modelConfigId, int maxRecords) {
        this.modelConfigId = modelConfigId;
        this.maxRecords = maxRecords;
        this.records = Collections.synchronizedList(new ArrayList<>(maxRecords));
    }

    public String getModelConfigId() { return modelConfigId; }

    public void record(ModelCallRecord call) {
        totalCalls.incrementAndGet();
        if (call.isSuccess()) {
            totalSuccess.incrementAndGet();
        } else {
            totalFailures.incrementAndGet();
        }
        synchronized (records) {
            if (records.size() >= maxRecords) {
                records.remove(0);
            }
            records.add(call);
        }
    }

    public long getTotalCalls() { return totalCalls.get(); }
    public long getTotalSuccess() { return totalSuccess.get(); }
    public long getTotalFailures() { return totalFailures.get(); }

    public double getSuccessRate() {
        long total = totalCalls.get();
        return total == 0 ? 0.0 : (double) totalSuccess.get() / total;
    }

    /** Average response latency in milliseconds across the rolling window. */
    public double getAverageLatencyMs() {
        synchronized (records) {
            if (records.isEmpty()) return 0.0;
            long sum = 0;
            int count = 0;
            for (ModelCallRecord r : records) {
                if (r.isSuccess()) {
                    sum += r.getLatencyMs();
                    count++;
                }
            }
            return count == 0 ? 0.0 : (double) sum / count;
        }
    }

    /** P50 (median) latency in ms. */
    public long getP50LatencyMs() { return percentileLatency(0.50); }

    /** P95 latency in ms. */
    public long getP95LatencyMs() { return percentileLatency(0.95); }

    private long percentileLatency(double p) {
        synchronized (records) {
            if (records.isEmpty()) return 0L;
            List<Long> latencies = new ArrayList<>();
            for (ModelCallRecord r : records) {
                if (r.isSuccess()) latencies.add(r.getLatencyMs());
            }
            if (latencies.isEmpty()) return 0L;
            Collections.sort(latencies);
            int idx = Math.min(latencies.size() - 1, (int) Math.ceil(latencies.size() * p) - 1);
            return latencies.get(Math.max(0, idx));
        }
    }

    /** Average prompt tokens (estimated) per call. */
    public double getAveragePromptTokens() {
        synchronized (records) {
            if (records.isEmpty()) return 0.0;
            long sum = 0;
            for (ModelCallRecord r : records) sum += r.getEstimatedPromptTokens();
            return (double) sum / records.size();
        }
    }

    /** Average response tokens (estimated) per call. */
    public double getAverageResponseTokens() {
        synchronized (records) {
            if (records.isEmpty()) return 0.0;
            long sum = 0;
            for (ModelCallRecord r : records) sum += r.getEstimatedResponseTokens();
            return (double) sum / records.size();
        }
    }

    /** Average total tokens (estimated) per call. */
    public double getAverageTotalTokens() {
        return getAveragePromptTokens() + getAverageResponseTokens();
    }

    /** Average tokens per second of generation (estimated). */
    public double getAverageTokensPerSecond() {
        synchronized (records) {
            if (records.isEmpty()) return 0.0;
            double tpsSum = 0;
            int count = 0;
            for (ModelCallRecord r : records) {
                if (r.isSuccess() && r.getLatencyMs() > 0) {
                    double seconds = r.getLatencyMs() / 1000.0;
                    tpsSum += r.getEstimatedResponseTokens() / seconds;
                    count++;
                }
            }
            return count == 0 ? 0.0 : tpsSum / count;
        }
    }

    /** Returns a defensive copy of the rolling call records. */
    public List<ModelCallRecord> getRecords() {
        synchronized (records) {
            return new ArrayList<>(records);
        }
    }

    public void reset() {
        totalCalls.set(0);
        totalSuccess.set(0);
        totalFailures.set(0);
        synchronized (records) {
            records.clear();
        }
    }
}
