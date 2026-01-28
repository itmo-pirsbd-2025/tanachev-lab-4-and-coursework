package lab.search.vector;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class DummyEmbeddingProviderTest {

    @Test
    void embed_isDeterministic_andHasCorrectDim() {
        DummyEmbeddingProvider p = new DummyEmbeddingProvider(64);

        float[] a = p.embed("Hello world");
        float[] b = p.embed("Hello world");
        float[] c = p.embed("Different text");

        assertEquals(64, a.length);
        assertEquals(64, b.length);
        assertEquals(64, c.length);

        for (int i = 0; i < 64; i++) {
            assertEquals(a[i], b[i], 1e-7);
        }

        boolean differs = false;
        for (int i = 0; i < 64; i++) {
            if (Math.abs(a[i] - c[i]) > 1e-6) { differs = true; break; }
        }
        assertTrue(differs);
    }
}