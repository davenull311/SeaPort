package cmsc335.project4;

/**
 * Common identity of a CMSC 335 world record. The parent remains the ID
 * from the input, even after a ship has moved on to a different berth.
 * @author davenull
 */
abstract class Thing implements Comparable<Thing> {
    private final String name;
    private final int index;
    private final int parent;

    Thing(World.Row row) {
        name = row.text("name");
        index = row.integer("ID");
        parent = row.integer("parent ID");
        if (index == 0) throw row.error("ID 0 is reserved for the world.");
    }

    protected int getIndex() {
        return this.index;
    }

    protected String getName() {
        return this.name;
    }

    protected int getParent() {
        return this.parent;
    }

    @Override
    public String toString() {
        return this.getName() + " " + this.getIndex();
    }

    /** IDs are unique within a world. The UI may sort copies by other fields. */
    @Override
    public int compareTo(Thing other) {
        return Integer.compare(index, other.index);
    }
}
