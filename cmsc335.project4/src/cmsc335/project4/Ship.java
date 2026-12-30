package cmsc335.project4;

import java.util.ArrayList;
import java.util.List;

/**
 * Physical dimensions and work shared by cargo and passenger ships.
 * A null dock can mean either queued or departed. The port's FIFO
 * distinguishes these cases without a second mutable status flag.
 * @author davenull
 */
abstract class Ship extends Thing {
    private final double draft, length, weight, width;
    private final List<Job> jobs = new ArrayList<>();
    private Dock dock;

    Ship(World.Row row) {
        super(row);
        weight = row.number("weight");
        length = row.number("length");
        width = row.number("width");
        draft = row.number("draft");
    }

    /** Called only by Dock when mooring or releasing this ship. */
    void setDock(Dock dock) {
        this.dock = dock;
    }

    protected double getWeight() {
        return this.weight;
    }

    protected double getLength() {
        return this.length;
    }

    protected double getWidth() {
        return this.width;
    }

    protected double getDraft() {
        return this.draft;
    }

    protected List<Job> getJobs() {
        return this.jobs;
    }

    protected Dock getDock() {
        return this.dock;
    }

    boolean finished() {
        return jobs.stream().allMatch(Job::terminal);
    }
}
