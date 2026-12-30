package cmsc335.project4;

/**
 * Cargo ship manifest fields, in the original world-file order.
 * @author davenull
 */
final class CargoShip extends Ship {
    private final double cargoWeight, cargoVolume, cargoValue;

    CargoShip(World.Row row) {
        super(row);
        cargoWeight = row.number("cargo weight");
        cargoVolume = row.number("cargo volume");
        cargoValue = row.number("cargo value");
    }

    protected double getCargoWeight() {
        return this.cargoWeight;
    }

    protected double getCargoVolume() {
        return this.cargoVolume;
    }

    protected double getCargoValue() {
        return this.cargoValue;
    }
}
