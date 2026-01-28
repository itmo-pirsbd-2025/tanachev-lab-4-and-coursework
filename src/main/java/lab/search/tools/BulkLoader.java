package lab.search.tools;

import io.grpc.ManagedChannel;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import lab.search.grpc.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class BulkLoader {

    public static void main(String[] args) throws Exception {
        if (args.length < 5) {
            System.out.println("Error (exmpl): BulkLoader localhost 4015 war_and_peace.txt 500 wap --wait");
            return;
        }

        String host = args[0];
        int port = Integer.parseInt(args[1]);
        Path file = Path.of(args[2]);
        int parts = Integer.parseInt(args[3]);
        String idPrefix = args[4];
        boolean wait = args.length >= 6 && args[5].equals("--wait");

        String text = Files.readString(file, StandardCharsets.UTF_8);
        List<String> chunks = splitIntoParts(text, parts);

        ManagedChannel ch = NettyChannelBuilder.forAddress(host, port)
                .usePlaintext()
                .build();

        try {
            SearchServiceGrpc.SearchServiceBlockingStub search = SearchServiceGrpc.newBlockingStub(ch);
            JobServiceGrpc.JobServiceBlockingStub jobs = JobServiceGrpc.newBlockingStub(ch);

            System.out.printf("Loaded file %s, length=%d chars, parts=%d%n", file, text.length(), chunks.size());

            List<String> jobIds = new ArrayList<>(chunks.size());

            long t0 = System.nanoTime();
            for (int i = 0; i < chunks.size(); i++) {
                String id = idPrefix + "-" + (i + 1);
                String chunk = chunks.get(i);

                JobId jobId = search.indexDocument(IndexRequest.newBuilder()
                        .setDoc(Document.newBuilder().setId(id).setText(chunk).build())
                        .build());

                jobIds.add(jobId.getId());

                if ((i + 1) % 25 == 0 || (i + 1) == chunks.size()) {
                    System.out.printf("Submitted %d/%d%n", (i + 1), chunks.size());
                }
            }

            if (wait) {
                System.out.println("Waiting for jobs to finish...");
                waitAll(jobs, jobIds, Duration.ofMinutes(5));
                long ms = (System.nanoTime() - t0) / 1_000_000;
                System.out.printf("DONE. Submitted=%d, time=%d ms%n", jobIds.size(), ms);
            } else {
                System.out.println("Submitted all. Use JobService to poll if needed (or pass --wait).");
            }
        } finally {
            ch.shutdownNow();
        }
    }

    private static List<String> splitIntoParts(String text, int parts) {
        int n = Math.max(1, parts);
        String t = text.replace("\r\n", "\n"); // нормализуем переносы

        int total = t.length();
        int target = Math.max(1, total / n);

        ArrayList<String> out = new ArrayList<>(n);

        int pos = 0;
        for (int i = 0; i < n; i++) {
            if (pos >= total) break;

            int end = (i == n - 1) ? total : Math.min(total, pos + target);

            int best = findBestCut(t, end, 800);
            if (best > pos) end = best;

            String chunk = t.substring(pos, end).trim();
            if (!chunk.isEmpty()) out.add(chunk);

            pos = end;
        }

        if (pos < total) {
            String tail = t.substring(pos).trim();
            if (!tail.isEmpty()) out.add(tail);
        }

        return out;
    }

    private static int findBestCut(String t, int around, int window) {
        int total = t.length();
        int from = Math.max(0, around - window);
        int to = Math.min(total, around + window);

        int forward = t.indexOf("\n\n", around);
        if (forward != -1 && forward < to) return forward;

        int back = t.lastIndexOf("\n\n", around);
        if (back != -1 && back > from) return back;

        return around;
    }

    private static void waitAll(JobServiceGrpc.JobServiceBlockingStub jobs, List<String> jobIds, Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();

        int done = 0;
        boolean[] finished = new boolean[jobIds.size()];

        while (done < jobIds.size()) {
            if (System.nanoTime() > deadline) {
                throw new RuntimeException("Timeout waiting jobs: done=" + done + "/" + jobIds.size());
            }

            for (int i = 0; i < jobIds.size(); i++) {
                if (finished[i]) continue;

                JobInfo info = jobs.getJob(GetJobRequest.newBuilder().setId(jobIds.get(i)).build());
                switch (info.getStatus()) {
                    case DONE -> {
                        finished[i] = true;
                        done++;
                        if (done % 25 == 0 || done == jobIds.size()) {
                            System.out.printf("Finished %d/%d%n", done, jobIds.size());
                        }
                    }
                    case FAILED -> throw new RuntimeException("Job failed: " + info.getId() + " err=" + info.getError());
                    default -> {

                    }
                }
            }

            try { Thread.sleep(50); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("Interrupted");
            }
        }
    }
}