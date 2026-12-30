package cmsc335.project4;

/**
 * Passenger ship manifest fields, in the original world-file order.
 * @author davenull
 */
final class PassengerShip extends Ship {
    private final int numberOfPassengers, numberOfRooms, numberOfOccupiedRooms;

    PassengerShip(World.Row row) {
        super(row);
        numberOfPassengers = row.integer("number of passengers");
        numberOfRooms = row.integer("number of rooms");
        numberOfOccupiedRooms = row.integer("number of occupied rooms");
    }

    protected int getNumberOfPassengers() {
        return this.numberOfPassengers;
    }

    protected int getNumberOfRooms() {
        return this.numberOfRooms;
    }

    protected int getNumberOfOccupiedRooms() {
        return this.numberOfOccupiedRooms;
    }
}
