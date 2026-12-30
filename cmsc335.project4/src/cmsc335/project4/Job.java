package cmsc335.project4;

import java.util.*;

/**
 * One interval of simulated work. The scheduler owns transitions, so
 * cancellation never races a sleeping thread or touches a UI component.
 */
final class Job extends Thing {
    enum Status { WAITING, RUNNING, PAUSED, COMPLETED, CANCELLED, BLOCKED }

    final long duration;
    final Map<String, Integer> requirements = new LinkedHashMap<>();
    final List<Person> workers = new ArrayList<>();
    long remaining;
    Status status = Status.WAITING;
    String reason = "Awaiting berth";

    Job(World.Row row) {
        super(row);
        // Round once at the input boundary. Keep comparisons exact thereafter.
        double seconds = row.number("duration");
        duration = Math.round(seconds * 1000);
        if (duration < 1 || seconds > 86_400_000)
            throw row.error("Duration must round to at least 1 ms and be at most 1,000 days.");
        remaining = duration;
        while (row.more()) requirements.merge(row.text("skill"), 1, Integer::sum);
    }

    boolean terminal() {
        return status == Status.COMPLETED || status == Status.CANCELLED || status == Status.BLOCKED;
    }

    /** A paused job holds its crew. Every terminal transition releases it once. */
    void finish(Status outcome, String explanation) {
        workers.forEach(worker -> worker.assignment = null);
        workers.clear();
        status = outcome;
        reason = explanation;
    }

    void control(String command) {
        switch (command) {
            case "pause" -> {
                if (status == Status.RUNNING) {
                    status = Status.PAUSED;
                    return;
                }
            }
            case "resume" -> {
                if (status == Status.PAUSED) {
                    status = Status.RUNNING;
                    return;
                }
            }
            case "cancel" -> {
                if (!terminal()) {
                    finish(Status.CANCELLED, "Cancelled by operator");
                    return;
                }
            }
            default -> throw new IllegalArgumentException("Unknown job command.");
        }
        throw new IllegalArgumentException("Job status changed. Refresh and try again.");
    }
}
