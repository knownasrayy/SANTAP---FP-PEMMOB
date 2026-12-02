package com.santap.app.ai.logging;

import com.santap.app.data.model.MoodSessionLog;
import com.santap.app.data.model.RecommendationLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Kontrak penyimpanan riwayat sesi mood & rekomendasi AI ke database lokal (Room DB / SQLite).
 * Dipanggil secara asynchronous dari background thread (ExecutorService).
 */
public interface AiSessionLogger {

    long insertMoodSession(MoodSessionLog sessionLog);

    void insertRecommendationLogs(List<RecommendationLog> logs);

    /**
     * Implementasi in-memory default untuk pengujian mandiri sebelum Room DAO disambungkan.
     */
    class InMemory implements AiSessionLogger {
        private final AtomicLong sessionIdSeq = new AtomicLong(1);
        private final AtomicLong recIdSeq = new AtomicLong(1);
        private final List<MoodSessionLog> sessions = Collections.synchronizedList(new ArrayList<>());
        private final List<RecommendationLog> recommendations = Collections.synchronizedList(new ArrayList<>());

        @Override
        public long insertMoodSession(MoodSessionLog sessionLog) {
            long id = sessionIdSeq.getAndIncrement();
            sessionLog.id = id;
            sessions.add(sessionLog);
            return id;
        }

        @Override
        public void insertRecommendationLogs(List<RecommendationLog> logs) {
            if (logs == null) {
                return;
            }
            for (RecommendationLog log : logs) {
                log.id = recIdSeq.getAndIncrement();
                recommendations.add(log);
            }
        }

        public List<MoodSessionLog> getSessions() {
            return new ArrayList<>(sessions);
        }

        public List<RecommendationLog> getRecommendations() {
            return new ArrayList<>(recommendations);
        }
    }
}
