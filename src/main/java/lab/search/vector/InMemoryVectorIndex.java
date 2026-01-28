package lab.search.vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryVectorIndex implements VectorIndex {

    private final ConcurrentHashMap<String, float[]> vectors = new ConcurrentHashMap<>();

    @Override
    public void upsert(String id, float[] vector) {
        vectors.put(id, vector);
    }

    @Override
    public void delete(String id) {
        vectors.remove(id);
    }

    @Override
    public List<Hit> search(float[] query, int topK) {
        int k = Math.max(1, topK);

        PriorityQueue<Hit> pq = new PriorityQueue<>(Comparator.comparingDouble(Hit::score));
        for (var e : vectors.entrySet()) {
            float score = cosine(query, e.getValue());
            Hit h = new Hit(e.getKey(), score);

            if (pq.size() < k) {
                pq.add(h);
            } else if (score > pq.peek().score()) {
                pq.poll();
                pq.add(h);
            }
        }

        ArrayList<Hit> out = new ArrayList<>(pq);
        out.sort((a, b) -> Float.compare(b.score(), a.score()));
        return out;
    }

    private static float cosine(float[] a, float[] b) {
        if (a.length == 0 || a.length != b.length) return 0f;

        double dot = 0.0;
        double na = 0.0;
        double nb = 0.0;

        for (int i = 0; i < a.length; i++) {
            double x = a[i];
            double y = b[i];
            dot += x * y;
            na += x * x;
            nb += y * y;
        }

        if (na == 0.0 || nb == 0.0) return 0f;
        return (float) (dot / (Math.sqrt(na) * Math.sqrt(nb)));
    }
}