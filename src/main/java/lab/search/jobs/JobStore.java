package lab.search.jobs;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class JobStore {

    public enum Status { QUEUED, RUNNING, DONE, FAILED }

    public static final class Job {
        public final String id;
        public volatile Status status;
        public volatile String error;

        Job(String id) {
            this.id = id;
            this.status = Status.QUEUED;
        }
    }

    private final Map<String, Job> jobs = new ConcurrentHashMap<>();

    public Job create() {
        String id = UUID.randomUUID().toString();
        Job j = new Job(id);
        jobs.put(id, j);
        return j;
    }

    public Job get(String id) {
        return jobs.get(id);
    }
}