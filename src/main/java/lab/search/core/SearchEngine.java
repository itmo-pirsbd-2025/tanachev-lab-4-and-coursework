package lab.search.core;

import lab.search.jobs.IndexJobQueue;
import lab.search.jobs.JobStore;
import lab.search.vector.EmbeddingProvider;
import lab.search.vector.VectorIndex;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class SearchEngine implements AutoCloseable {

    private final LuceneIndex lucene;
    private final VectorIndex vectors;
    private final EmbeddingProvider embeddings;

    private final JobStore jobs = new JobStore();
    private final IndexJobQueue queue = new IndexJobQueue();

    private final Thread worker;
    private final AtomicBoolean running = new AtomicBoolean(true);

    public SearchEngine(LuceneIndex lucene, VectorIndex vectors, EmbeddingProvider embeddings) {
        this.lucene = Objects.requireNonNull(lucene);
        this.vectors = Objects.requireNonNull(vectors);
        this.embeddings = Objects.requireNonNull(embeddings);

        this.worker = new Thread(this::runWorker, "index-worker");
        this.worker.start();
    }

    public String indexAsync(String id, String text) {
        JobStore.Job job = jobs.create();

        queue.submit(() -> {
            job.status = JobStore.Status.RUNNING;
            try {
                lucene.upsert(id, text);
                vectors.upsert(id, embeddings.embed(text));
                lucene.commitAndRefresh();
                job.status = JobStore.Status.DONE;
            } catch (Exception e) {
                job.status = JobStore.Status.FAILED;
                job.error = e.toString();
            }
        });

        return job.id;
    }

    public String deleteAsync(String id) {
        JobStore.Job job = jobs.create();

        queue.submit(() -> {
            job.status = JobStore.Status.RUNNING;
            try {
                lucene.delete(id);
                vectors.delete(id);
                lucene.commitAndRefresh();
                job.status = JobStore.Status.DONE;
            } catch (Exception e) {
                job.status = JobStore.Status.FAILED;
                job.error = e.toString();
            }
        });

        return job.id;
    }

    public JobStore.Job getJob(String jobId) {
        return jobs.get(jobId);
    }

    public List<LuceneIndex.Hit> searchText(String query, int topK) throws Exception {
        return lucene.searchText(query, topK);
    }

    public float[] embed(String text) {
        return embeddings.embed(text);
    }

    public String getTextById(String id) throws Exception {
        return lucene.getTextById(id);
    }

    public List<HybridHit> searchVector(float[] queryVector, int topK) {
        var hits = vectors.search(queryVector, topK);
        ArrayList<HybridHit> out = new ArrayList<>(hits.size());
        for (var h : hits) {
            out.add(new HybridHit(h.id(), h.score(), null));
        }
        return out;
    }

    public List<HybridHit> searchHybrid(String query, float[] vector, float alpha, int topK) throws Exception {
        int k = Math.max(1, topK);
        float a = clamp01(alpha);

        var textHits = lucene.searchText(query, k);
        var vecHits = vectors.search(vector, k);

        Map<String, Float> text = new HashMap<>();
        Map<String, String> textById = new HashMap<>();
        float maxText = 0f;
        for (var h : textHits) {
            text.put(h.id(), h.score());
            textById.put(h.id(), h.text());
            if (h.score() > maxText) maxText = h.score();
        }

        Map<String, Float> vec = new HashMap<>();
        float maxVec = 0f;
        for (var h : vecHits) {
            vec.put(h.id(), h.score());
            if (h.score() > maxVec) maxVec = h.score();
        }

        HashSet<String> all = new HashSet<>();
        all.addAll(text.keySet());
        all.addAll(vec.keySet());

        PriorityQueue<HybridHit> pq = new PriorityQueue<>(Comparator.comparingDouble(HybridHit::score));

        for (String id : all) {
            float ts = normalize(text.getOrDefault(id, 0f), maxText);
            float vs = normalize(vec.getOrDefault(id, 0f), maxVec);
            float score = a * ts + (1f - a) * vs;

            String storedText = textById.get(id);

            HybridHit hh = new HybridHit(id, score, storedText);
            if (pq.size() < k) pq.add(hh);
            else if (score > pq.peek().score()) {
                pq.poll();
                pq.add(hh);
            }
        }

        ArrayList<HybridHit> out = new ArrayList<>(pq);
        out.sort((x, y) -> Float.compare(y.score, x.score));
        return out;
    }

    private static final int COMMIT_EVERY_TASKS = 50;
    private static final long COMMIT_EVERY_MILLIS = 200;

    private void runWorker() {
        int sinceCommit = 0;
        long lastCommitAt = System.nanoTime();

        while (running.get()) {
            try {
                var task = queue.poll(50, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (task != null) {
                    task.run();
                    sinceCommit++;
                }

                long now = System.nanoTime();
                boolean timeElapsed = (now - lastCommitAt) >= java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(COMMIT_EVERY_MILLIS);
                boolean enoughTasks = sinceCommit >= COMMIT_EVERY_TASKS;

                if (sinceCommit > 0 && (timeElapsed || enoughTasks)) {
                    try {
                        lucene.commitAndRefresh();
                    } catch (Exception e) {
                        System.err.println("commitAndRefresh failed: " + e);
                    }
                    sinceCommit = 0;
                    lastCommitAt = now;
                }

            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Throwable t) {
                System.err.println("index-worker error: " + t);
            }
        }

        if (sinceCommit > 0) {
            try {
                lucene.commitAndRefresh();
            } catch (Exception e) {
                System.err.println("final commitAndRefresh failed: " + e);
            }
        }
    }

    private static float clamp01(float x) {
        if (x < 0f) return 0f;
        if (x > 1f) return 1f;
        return x;
    }

    private static float normalize(float v, float max) {
        if (max <= 0f) return 0f;
        return v / max;
    }

    @Override
    public void close() throws Exception {
        running.set(false);
        worker.interrupt();
        worker.join();
        lucene.close();
    }

    public static final class HybridHit {
        public final String id;
        public final float score;
        public final String text;

        public HybridHit(String id, float score, String text) {
            this.id = id;
            this.score = score;
            this.text = text;
        }

        public float score() { return score; }
    }
}