package cmsc335.project4;

import java.util.*;

/**
 * Parse the original six line types into a private candidate world.
 * First index every record, then link in dependency order. A bad file
 * cannot partially replace the live simulation, and parents can follow
 * their children in the file. File order within each type is preserved.
 */
final class World {
    final List<SeaPort> ports = new ArrayList<>();
    final Map<Integer, Thing> things = new LinkedHashMap<>();

    /** Field cursor with line-aware errors and locale-independent decimals. */
    static final class Row {
        final int line;
        private final String[] fields;
        private int cursor;

        Row(int line, String text) {
            this.line = line;
            fields = text.split("\\s+");
        }

        IllegalArgumentException error(String reason) {
            return new IllegalArgumentException("Line " + line + " — " + reason);
        }

        boolean more() {
            return cursor < fields.length;
        }

        String text(String label) {
            if (!more()) throw error("Missing " + label + ".");
            return fields[cursor++];
        }

        int integer(String label) {
            try {
                int value = Integer.parseInt(text(label));
                if (value >= 0) return value;
            } catch (NumberFormatException ignored) {
                // Use the same message for negative, malformed and oversized values.
            }
            throw error("Expected a nonnegative integer for " + label + ".");
        }

        double number(String label) {
            try {
                double value = Double.parseDouble(text(label));
                if (Double.isFinite(value) && value >= 0) return value;
            } catch (NumberFormatException ignored) {
                // Never expose the raw parser exception to the operator.
            }
            throw error("Expected a finite nonnegative number for " + label + ".");
        }
    }

    World(String source) {
        Map<Thing, Row> rows = new LinkedHashMap<>();
        int line = 0;
        for (String raw : source.replaceFirst("^\uFEFF", "").split("\\R")) {
            line++;
            String text = raw.split("//|#", 2)[0].strip();
            if (text.isEmpty()) continue;
            Row row = new Row(line, text);
            Thing item = switch (row.text("record type")) {
                case "port" -> new SeaPort(row);
                case "dock" -> new Dock(row);
                case "cship" -> new CargoShip(row);
                case "pship" -> new PassengerShip(row);
                case "person" -> new Person(row);
                case "job" -> new Job(row);
                default -> throw row.error("Unknown record type.");
            };
            if (row.more()) throw row.error("Unexpected extra field.");
            if (things.putIfAbsent(item.getIndex(), item) != null)
                throw row.error("Duplicate ID " + item.getIndex() + ".");
            rows.put(item, row);
            if (item instanceof SeaPort port) ports.add(port);
        }
        if (ports.isEmpty()) throw new IllegalArgumentException("Include at least one port.");

        rows.forEach((item, row) -> {
            if (item instanceof Dock dock) portOf(dock, row).docks.add(dock);
            if (item instanceof Person person) portOf(person, row).crew.add(person);
        });
        rows.forEach((item, row) -> {
            if (!(item instanceof Ship ship)) return;
            SeaPort port;
            if (things.get(ship.getParent()) instanceof Dock dock) {
                if (dock.getShip() != null) throw row.error("Dock is already occupied.");
                dock.setShip(ship);
                port = portOf(dock, row);
            } else {
                port = portOf(ship, row);
                port.queue.add(ship);
            }
            port.ships.add(ship);
        });
        rows.forEach((item, row) -> {
            if (!(item instanceof Job job)) return;
            // Some old files identify work by the initially occupied dock.
            Thing parent = things.get(job.getParent());
            if (parent instanceof Dock dock) parent = dock.getShip();
            if (!(parent instanceof Ship ship))
                throw row.error("Expected a ship or occupied dock for job " + job.getIndex() + ".");
            ship.getJobs().add(job);
        });
    }

    private SeaPort portOf(Thing item, Row row) {
        if (things.get(item.getParent()) instanceof SeaPort port) return port;
        throw row.error("Expected a port for parent " + item.getParent() + ".");
    }
}
