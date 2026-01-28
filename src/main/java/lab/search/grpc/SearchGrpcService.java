package lab.search.grpc;

import io.grpc.stub.StreamObserver;
import lab.search.core.LuceneIndex;
import lab.search.core.SearchEngine;

import java.util.List;

public final class SearchGrpcService extends SearchServiceGrpc.SearchServiceImplBase {

    private final SearchEngine engine;

    public SearchGrpcService(SearchEngine engine) {
        this.engine = engine;
    }

    @Override
    public void indexDocument(IndexRequest request, StreamObserver<JobId> responseObserver) {
        String id = request.getDoc().getId();
        String text = request.getDoc().getText();

        String jobId = engine.indexAsync(id, text);
        responseObserver.onNext(JobId.newBuilder().setId(jobId).build());
        responseObserver.onCompleted();
    }

    @Override
    public void deleteDocument(DeleteRequest request, StreamObserver<JobId> responseObserver) {
        String jobId = engine.deleteAsync(request.getId());
        responseObserver.onNext(JobId.newBuilder().setId(jobId).build());
        responseObserver.onCompleted();
    }

    @Override
    public void searchText(SearchTextRequest request, StreamObserver<SearchResponse> responseObserver) {
        try {
            List<LuceneIndex.Hit> hits = engine.searchText(request.getQuery(), request.getTopK());

            SearchResponse.Builder resp = SearchResponse.newBuilder();
            for (var h : hits) {
                resp.addHits(Hit.newBuilder().setId(h.id()).setScore(h.score()).setText(h.text()).build());
            }

            responseObserver.onNext(resp.build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            responseObserver.onError(e);
        }
    }

    @Override
    public void searchVector(SearchVectorRequest request, StreamObserver<SearchResponse> responseObserver) {
        float[] v = new float[request.getVectorCount()];
        for (int i = 0; i < v.length; i++) v[i] = request.getVector(i);

        var hits = engine.searchVector(v, request.getTopK());

        SearchResponse.Builder resp = SearchResponse.newBuilder();
        for (var h : hits) {
            Hit.Builder hb = Hit.newBuilder().setId(h.id).setScore(h.score);
            try {
                String text = engine.getTextById(h.id);
                if (text != null) hb.setText(text);
            } catch (Exception ignored) {

            }
            resp.addHits(hb.build());
        }

        responseObserver.onNext(resp.build());
        responseObserver.onCompleted();
    }

    @Override
    public void searchHybrid(SearchHybridRequest request, StreamObserver<SearchResponse> responseObserver) {
        float[] v = new float[request.getVectorCount()];
        for (int i = 0; i < v.length; i++) v[i] = request.getVector(i);

        try {
            var hits = engine.searchHybrid(request.getQuery(), v, request.getAlpha(), request.getTopK());

            SearchResponse.Builder resp = SearchResponse.newBuilder();
            for (var h : hits) {
                Hit.Builder hb = Hit.newBuilder().setId(h.id).setScore(h.score);
                if (h.text != null) hb.setText(h.text);
                resp.addHits(hb.build());
            }

            responseObserver.onNext(resp.build());
            responseObserver.onCompleted();
        } catch (Exception e) {
            responseObserver.onError(e);
        }
    }
}