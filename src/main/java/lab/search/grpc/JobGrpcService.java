package lab.search.grpc;

import io.grpc.stub.StreamObserver;
import lab.search.jobs.JobStore;
import lab.search.core.SearchEngine;

public final class JobGrpcService extends JobServiceGrpc.JobServiceImplBase {

    private final SearchEngine engine;

    public JobGrpcService(SearchEngine engine) {
        this.engine = engine;
    }

    @Override
    public void getJob(GetJobRequest request, StreamObserver<JobInfo> responseObserver) {
        JobStore.Job j = engine.getJob(request.getId());

        if (j == null) {
            responseObserver.onNext(
                    JobInfo.newBuilder()
                            .setId(request.getId())
                            .setStatus(JobStatus.FAILED)
                            .setError("Job not found")
                            .build()
            );
            responseObserver.onCompleted();
            return;
        }

        JobStatus status = switch (j.status) {
            case QUEUED -> JobStatus.QUEUED;
            case RUNNING -> JobStatus.RUNNING;
            case DONE -> JobStatus.DONE;
            case FAILED -> JobStatus.FAILED;
        };

        JobInfo.Builder b = JobInfo.newBuilder().setId(j.id).setStatus(status);
        if (j.error != null) b.setError(j.error);

        responseObserver.onNext(b.build());
        responseObserver.onCompleted();
    }
}