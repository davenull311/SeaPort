package cmsc335.project4;

import java.util.*;

/**
 * Single-writer discrete-event simulation. All running jobs progress in
 * parallel in simulated time. No sleeps, wall-clock dependencies or UI
 * callbacks are needed to exercise a complete run in a unit test.
 */
final class Simulation {
    record Event(long time, int port, String message) {}

    final World world;
    final Deque<Event> events = new ArrayDeque<>();
    private final Map<Job, SeaPort> owners = new LinkedHashMap<>();
    long elapsed;
    int speed = 1;
    boolean paused;

    Simulation(String source) {
        world = new World(source);
        for (SeaPort port : world.ports) {
            for (Ship ship : port.ships) {
                for (Job job : ship.getJobs()) owners.put(job, port);
            }
            port.prepare(message -> log(port, message));
            dispatch(port);
        }
    }

    private void dispatch(SeaPort port) {
        port.dispatch(message -> log(port, message));
    }

    private void log(SeaPort port, String message) {
        events.addFirst(new Event(elapsed, port.getIndex(), message));
        if (events.size() > 300) events.removeLast();
    }

    boolean complete() {
        return owners.keySet().stream().allMatch(Job::terminal);
    }

    void control(int id, String action) {
        if (!(world.things.get(id) instanceof Job job))
            throw new IllegalArgumentException("Unknown job ID.");
        job.control(action);
        SeaPort port = owners.get(job);
        log(port, job.getName() + " (#" + id + ") — " + job.status);
        dispatch(port);
    }

    /**
     * Split a delayed poll at each completion boundary. If a tick spans
     * two jobs sharing one worker, only its unused tail goes to job two.
     * Release simultaneous finishers together before allocating anyone.
     */
    void advance(long millis) {
        if (paused) return;
        while (millis > 0) {
            var running = owners.keySet().stream()
                .filter(job -> job.status == Job.Status.RUNNING).toList();
            if (running.isEmpty()) return;
            long step = Math.min(millis, running.stream().mapToLong(j -> j.remaining).min().orElseThrow());
            elapsed += step;
            millis -= step;
            Set<SeaPort> changed = new LinkedHashSet<>();
            for (Job job : running) {
                job.remaining -= step;
                if (job.remaining == 0) {
                    job.finish(Job.Status.COMPLETED, "");
                    SeaPort port = owners.get(job);
                    log(port, job.getName() + " (#" + job.getIndex() + ") completed");
                    changed.add(port);
                }
            }
            changed.forEach(this::dispatch);
        }
    }
}
