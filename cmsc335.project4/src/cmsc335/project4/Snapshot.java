package cmsc335.project4;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Explicit, acyclic view of the simulation. Foreign keys are IDs, never
 * names, because different ports can contain equally named vessels.
 * Zero denotes a missing relationship and is reserved by the parser.
 */
final class Snapshot {
    private Snapshot() {}

    static String render(Simulation simulation, long revision) {
        return json(Map.of(
            "revision", revision, "elapsed", simulation.elapsed, "speed", simulation.speed,
            "paused", simulation.paused, "complete", simulation.complete(),
            "ports", simulation.world.ports.stream().map(Snapshot::port).toList(),
            "events", simulation.events.stream().map(event -> Map.of(
                "time", event.time(), "port", event.port(), "message", event.message())).toList()));
    }

    private static Map<String, Object> port(SeaPort port) {
        return Map.of(
            "id", port.getIndex(), "name", port.getName(),
            "docks", port.docks.stream().map(dock -> Map.of(
                "id", dock.getIndex(), "name", dock.getName(),
                "ship", dock.getShip() == null ? 0 : dock.getShip().getIndex())).toList(),
            "queue", port.queue.stream().map(Thing::getIndex).toList(),
            "ships", port.ships.stream().map(Snapshot::ship).toList(),
            "crew", port.crew.people.stream().map(person -> Map.of(
                "id", person.getIndex(), "name", person.getName(), "skill", person.getSkill(),
                "job", person.assignment == null ? 0 : person.assignment.getIndex())).toList());
    }

    private static Map<String, Object> ship(Ship ship) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", ship.getIndex());
        data.put("name", ship.getName());
        data.put("dock", ship.getDock() == null ? 0 : ship.getDock().getIndex());
        data.put("weight", ship.getWeight());
        data.put("length", ship.getLength());
        data.put("width", ship.getWidth());
        data.put("draft", ship.getDraft());
        if (ship instanceof CargoShip cargo) {
            data.put("type", "Cargo");
            data.put("manifest", Map.of("Cargo weight", cargo.getCargoWeight(),
                "Cargo volume", cargo.getCargoVolume(), "Cargo value", cargo.getCargoValue()));
        } else if (ship instanceof PassengerShip liner) {
            data.put("type", "Passenger");
            data.put("manifest", Map.of("Passengers", liner.getNumberOfPassengers(),
                "Rooms", liner.getNumberOfRooms(), "Occupied rooms", liner.getNumberOfOccupiedRooms()));
        }
        data.put("jobs", ship.getJobs().stream().map(job -> Map.of(
            "id", job.getIndex(), "name", job.getName(), "duration", job.duration,
            "remaining", job.remaining, "status", job.status.name(), "reason", job.reason,
            "needs", job.requirements, "workers", job.workers.stream().map(Thing::getIndex).toList()
        )).toList());
        return data;
    }

    /** Only the finite numbers, booleans, strings, maps and lists above are supported. */
    private static String json(Object value) {
        return switch (value) {
            case String s -> quote(s);
            case Number n -> n.toString();
            case Boolean b -> b.toString();
            case List<?> list -> list.stream().map(Snapshot::json).collect(Collectors.joining(",", "[", "]"));
            case Map<?, ?> map -> map.entrySet().stream()
                .map(pair -> quote((String) pair.getKey()) + ":" + json(pair.getValue()))
                .collect(Collectors.joining(",", "{", "}"));
            default -> throw new IllegalArgumentException("Unsupported snapshot value.");
        };
    }

    private static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '"' || ch == '\\') out.append('\\');
            if (ch < 32) out.append(String.format("\\u%04x", (int) ch));
            else out.append(ch);
        }
        return out.append('"').toString();
    }
}
