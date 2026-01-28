package lab.search.vector;

public interface EmbeddingProvider {
    float[] embed(String text);
}