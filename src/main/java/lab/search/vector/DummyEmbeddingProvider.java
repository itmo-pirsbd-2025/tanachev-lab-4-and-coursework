package lab.search.vector;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

public final class DummyEmbeddingProvider implements EmbeddingProvider {

    private final int dim;

    public DummyEmbeddingProvider(int dim) {
        if (dim < 4) throw new IllegalArgumentException("dim must be >= 4");
        this.dim = dim;
    }

    @Override
    public float[] embed(String text) {
        float[] v = new float[dim];
        if (text == null || text.isEmpty()) return v;

        byte[] bytes = text.toLowerCase().getBytes(StandardCharsets.UTF_8);

        CRC32 crc = new CRC32();
        crc.update(bytes);
        long seed = crc.getValue();

        long x = seed | 1L;
        for (int i = 0; i < dim; i++) {
            x ^= (x << 13);
            x ^= (x >>> 7);
            x ^= (x << 17);
            v[i] = (float) ((x % 2000) / 1000.0 - 1.0);
        }
        return v;
    }
}