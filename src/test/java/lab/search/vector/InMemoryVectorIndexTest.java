package lab.search.vector;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class InMemoryVectorIndexTest {

    @Test
    void search_returnsTopK_inDescendingScore() {
        InMemoryVectorIndex ix = new InMemoryVectorIndex();

        ix.upsert("a", new float[]{1, 0, 0, 0});
        ix.upsert("b", new float[]{0, 1, 0, 0});
        ix.upsert("c", new float[]{1, 0, 0, 0});

        List<VectorIndex.Hit> hits = ix.search(new float[]{1, 0, 0, 0}, 2);

        assertEquals(2, hits.size());
        assertTrue(hits.get(0).score() >= hits.get(1).score());

        assertTrue(hits.get(0).id().equals("a") || hits.get(0).id().equals("c"));
        assertTrue(hits.get(1).id().equals("a") || hits.get(1).id().equals("c"));
        assertNotEquals(hits.get(0).id(), hits.get(1).id());
    }

    @Test
    void search_withMismatchedDimensions_returnsZeros() {
        InMemoryVectorIndex ix = new InMemoryVectorIndex();
        ix.upsert("a", new float[]{1, 0, 0, 0});

        List<VectorIndex.Hit> hits = ix.search(new float[]{1, 0, 0}, 3);
        assertEquals(1, hits.size());
        assertEquals(0.0f, hits.get(0).score(), 1e-6);
    }

    @Test
    void delete_removesVector() {
        InMemoryVectorIndex ix = new InMemoryVectorIndex();
        ix.upsert("a", new float[]{1, 0, 0, 0});
        ix.delete("a");

        List<VectorIndex.Hit> hits = ix.search(new float[]{1, 0, 0, 0}, 10);
        assertTrue(hits.isEmpty());
    }
}