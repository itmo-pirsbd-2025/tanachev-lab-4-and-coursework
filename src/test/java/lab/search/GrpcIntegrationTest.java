package lab.search;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import lab.search.core.LuceneIndex;
import lab.search.core.SearchEngine;
import lab.search.grpc.*;
import lab.search.vector.DummyEmbeddingProvider;
import lab.search.vector.InMemoryVectorIndex;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GrpcIntegrationTest {

    private static Server server;
    private static ManagedChannel channel;

    private static SearchServiceGrpc.SearchServiceBlockingStub search;
    private static JobServiceGrpc.JobServiceBlockingStub jobs;

    private static SearchEngine engine;

    @BeforeAll
    static void setup() throws Exception {
        Path dir = Files.createTempDirectory("lucene-it-");
        int port = 4016;

        LuceneIndex lucene = new LuceneIndex(dir);
        engine = new SearchEngine(
                lucene,
                new InMemoryVectorIndex(),
                new DummyEmbeddingProvider(64)
        );

        server = NettyServerBuilder
                .forPort(port)
                .addService(new lab.search.grpc.SearchGrpcService(engine))
                .addService(new lab.search.grpc.JobGrpcService(engine))
                .build();

        server.start();

        channel = ManagedChannelBuilder.forAddress("localhost", port)
                .usePlaintext()
                .build();

        search = SearchServiceGrpc.newBlockingStub(channel);
        jobs = JobServiceGrpc.newBlockingStub(channel);
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (channel != null) channel.shutdownNow();
        if (server != null) server.shutdownNow();
        if (engine != null) engine.close();
    }

    @Test
    void indexThenSearchText() throws Exception {
        JobId job = search.indexDocument(
                IndexRequest.newBuilder()
                        .setDoc(Document.newBuilder().setId("1").setText("hello lucene world").build())
                        .build()
        );

        waitDone(job.getId());

        SearchResponse resp = search.searchText(
                SearchTextRequest.newBuilder()
                        .setQuery("lucene")
                        .setTopK(10)
                        .build()
        );

        assertFalse(resp.getHitsList().isEmpty());
        assertEquals("1", resp.getHits(0).getId());
    }

    private static void waitDone(String jobId) throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            JobInfo info = jobs.getJob(GetJobRequest.newBuilder().setId(jobId).build());

            if (info.getStatus() == JobStatus.DONE) return;
            if (info.getStatus() == JobStatus.FAILED) fail("Job failed: " + info.getError());

            Thread.sleep(10);
        }
        fail("Job timeout");
    }
}