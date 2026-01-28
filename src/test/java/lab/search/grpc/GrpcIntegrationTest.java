package lab.search.grpc;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import lab.search.core.LuceneIndex;
import lab.search.core.SearchEngine;
import lab.search.vector.DummyEmbeddingProvider;
import lab.search.vector.InMemoryVectorIndex;
import org.junit.jupiter.api.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

public class GrpcIntegrationTest {

    private Server server;
    private ManagedChannel channel;

    private SearchServiceGrpc.SearchServiceBlockingStub search;
    private JobServiceGrpc.JobServiceBlockingStub jobs;

    private SearchEngine engine;

    @BeforeEach
    void setUp() throws Exception {
        Path dir = Files.createTempDirectory("lucene-test-");

        LuceneIndex lucene = new LuceneIndex(dir);
        engine = new SearchEngine(lucene, new InMemoryVectorIndex(), new DummyEmbeddingProvider(64));

        server = NettyServerBuilder
                .forPort(0) // random available port
                .addService(new SearchGrpcService(engine))
                .addService(new JobGrpcService(engine))
                .build()
                .start();

        int port = server.getPort();

        channel = NettyChannelBuilder.forAddress("localhost", port)
                .usePlaintext()
                .build();

        search = SearchServiceGrpc.newBlockingStub(channel);
        jobs = JobServiceGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void tearDown() throws Exception {
        if (channel != null) channel.shutdownNow();
        if (server != null) server.shutdownNow();
        if (engine != null) engine.close();
    }

    @Test
    void endToEnd_index_search_delete() {
        JobId jobId = search.indexDocument(IndexRequest.newBuilder()
                .setDoc(Document.newBuilder()
                        .setId("doc-1")
                        .setText("quick brown fox jumps over the lazy dog")
                        .build())
                .build());

        awaitDone(jobId.getId(), Duration.ofSeconds(3));

        SearchResponse resp = search.searchText(SearchTextRequest.newBuilder()
                .setQuery("quick fox")
                .setTopK(5)
                .build());

        assertFalse(resp.getHitsList().isEmpty());
        assertEquals("doc-1", resp.getHits(0).getId());

        JobId delJob = search.deleteDocument(DeleteRequest.newBuilder()
                .setId("doc-1")
                .build());

        awaitDone(delJob.getId(), Duration.ofSeconds(3));

        SearchResponse resp2 = search.searchText(SearchTextRequest.newBuilder()
                .setQuery("quick fox")
                .setTopK(5)
                .build());

        boolean stillThere = resp2.getHitsList().stream().anyMatch(h -> h.getId().equals("doc-1"));
        assertFalse(stillThere);
    }

    private void awaitDone(String id, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();

        while (System.nanoTime() < deadline) {
            JobInfo info = jobs.getJob(GetJobRequest.newBuilder().setId(id).build());
            switch (info.getStatus()) {
                case DONE -> { return; }
                case FAILED -> fail("Job failed: " + info.getError());
                default -> {
                    try { Thread.sleep(30); } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        fail("Interrupted");
                    }
                }
            }
        }
        fail("Job did not finish within " + timeout);
    }
}