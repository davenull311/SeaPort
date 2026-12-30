package cmsc335.project4;

/** A worker supplies one skill to at most one job in their home port. */
final class Person extends Thing {
    private final String skill;
    Job assignment;

    Person(World.Row row) {
        super(row);
        skill = row.text("skill");
    }

    protected String getSkill() {
        return this.skill;
    }
}
