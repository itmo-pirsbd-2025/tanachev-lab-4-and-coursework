package lab.search.grpc;

import io.grpc.stub.StreamObserver;
import lab.search.core.SearchEngine;

public final class EmbeddingGrpcService extends EmbeddingServiceGrpc.EmbeddingServiceImplBase {

    private final SearchEngine engine;

    public EmbeddingGrpcService(SearchEngine engine) {
        this.engine = engine;
    }

    @Override
    public void embed(EmbedRequest request, StreamObserver<EmbedResponse> responseObserver) {
        try {
            String text = request.getText();
            if (text == null) text = "";

            float[] v = engine.embed(text);

            EmbedResponse.Builder resp = EmbedResponse.newBuilder();
            for (float x : v) resp.addVector(x);

            responseObserver.onNext(resp.build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            responseObserver.onError(e);
        }
    }
}