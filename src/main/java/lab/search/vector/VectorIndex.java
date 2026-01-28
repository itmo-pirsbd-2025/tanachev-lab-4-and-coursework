package lab.search.vector;

import java.util.List;

public interface VectorIndex {
    void upsert(String id, float[] vector);
    void delete(String id);
    List<Hit> search(float[] query, int topK);

    record Hit(String id, float score) {}
}