package lab.search.jobs;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

public final class IndexJobQueue {
    public interface Task extends Runnable {}

    private final BlockingQueue<Task> q = new LinkedBlockingQueue<>(10_000);

    public void submit(Task t) {
        if (!q.offer(t)) {
            throw new IllegalStateException("Queue is full");
        }
    }

    public Task take() throws InterruptedException {
        return q.take();
    }

    public Task poll(long timeout, TimeUnit unit) throws InterruptedException {
        return q.poll(timeout, unit);
    }

    public int size() {
        return q.size();
    }
}