package cmsc335.project4;

import java.util.*;
import java.util.function.Consumer;

/**
 * One port's berths, FIFO and workers. Ships keep their full manifest after
 * departure so search, history and final outcomes are still meaningful.
 * @author davenull
 */
final class SeaPort extends Thing {
    final List<Dock> docks = new ArrayList<>();
    final Deque<Ship> queue = new ArrayDeque<>();
    final List<Ship> ships = new ArrayList<>();
    final ResourcePool crew = new ResourcePool();

    SeaPort(World.Row row) {
        super(row);
        if (getParent() != 0) throw row.error("A port must have parent 0.");
    }

    /** Impossible jobs must never pin a dock or prevent the clock from stopping. */
    void prepare(Consumer<String> log) {
        for (Ship ship : ships) {
            for (Job job : ship.getJobs()) {
                String reason = docks.isEmpty() ? "No docks at this port" : crew.shortage(job);
                if (!reason.isEmpty()) {
                    job.finish(Job.Status.BLOCKED, reason);
                    log.accept(job.getName() + " blocked on " + ship.getName() + " — " + reason);
                }
            }
        }
    }

    /**
     * Reconcile departures before reservations. Sorted UI views never mutate
     * this queue. A cancelled last job can remove even a still-queued vessel.
     */
    void dispatch(Consumer<String> log) {
        queue.removeIf(Ship::finished);
        for (Dock dock : docks) {
            Ship ship = dock.getShip();
            if (ship != null && ship.finished()) {
                log.accept(ship.getName() + " departed " + dock.getName());
                dock.setShip(null);
            }
            if (dock.getShip() == null && !queue.isEmpty()) {
                dock.setShip(queue.removeFirst());
                log.accept(dock.getShip().getName() + " moored at " + dock.getName());
            }
            if (dock.getShip() == null) continue;
            for (Job job : dock.getShip().getJobs()) {
                if (job.status != Job.Status.WAITING) continue;
                if (crew.reserve(job)) {
                    job.status = Job.Status.RUNNING;
                    job.reason = "";
                    log.accept(job.getName() + " started on " + dock.getShip().getName());
                } else {
                    job.reason = "Awaiting crew";
                }
            }
        }
    }
}
