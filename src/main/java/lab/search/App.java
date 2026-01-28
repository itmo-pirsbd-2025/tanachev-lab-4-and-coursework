package lab.search;

import io.grpc.Server;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import lab.search.core.LuceneIndex;
import lab.search.core.SearchEngine;
import lab.search.grpc.EmbeddingGrpcService;
import lab.search.grpc.JobGrpcService;
import lab.search.grpc.SearchGrpcService;
import lab.search.vector.DummyEmbeddingProvider;
import lab.search.vector.InMemoryVectorIndex;

import java.nio.file.Path;

public final class App {

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 4015;
        Path indexDir = Path.of(args.length > 1 ? args[1] : "work/lucene-index");

        LuceneIndex lucene = new LuceneIndex(indexDir);
        SearchEngine engine = new SearchEngine(
                lucene,
                new InMemoryVectorIndex(),
                new DummyEmbeddingProvider(64)
        );

        Server server = NettyServerBuilder
                .forPort(port)
                .addService(new SearchGrpcService(engine))
                .addService(new JobGrpcService(engine))
                .addService(new EmbeddingGrpcService(engine))
                .build();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                server.shutdown();
                engine.close();
            } catch (Exception ignored) {
            }
        }));

        server.start();
        System.out.println("gRPC server started on port " + port + ", indexDir=" + indexDir);
        server.awaitTermination();
    }
}