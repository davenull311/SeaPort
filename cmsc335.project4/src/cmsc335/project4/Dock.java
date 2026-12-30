package cmsc335.project4;

/** A single berth. Keep both sides of the dock–ship association in sync. */
final class Dock extends Thing {
    private Ship ship;

    Dock(World.Row row) {
        super(row);
    }

    void setShip(Ship ship) {
        if (this.ship != null) this.ship.setDock(null);
        this.ship = ship;
        if (ship != null) ship.setDock(this);
    }

    protected Ship getShip() {
        return this.ship;
    }
}
