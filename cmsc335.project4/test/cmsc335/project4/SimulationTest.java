package cmsc335.project4;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.util.List;
import static cmsc335.project4.Job.Status.*;

/**
 * Zero-dependency regression suite. Move simulated time directly, so tests
 * do not depend on the speed of a machine or the timing of a thread wakeup.
 */
public final class SimulationTest {
    private static final String PORT = """
        port Harbor 1 0
        dock East 2 1
        dock West 3 1
        cship Atlas 4 2 100 30 10 5 12 20 35
        pship Aurora 5 1 120 31 11 6 85 50 32
        person Jo 6 1 mechanic
        person Sky 7 1 welder
        """;
    private static int assertions;

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
        assertions++;
    }

    private static Job job(Simulation sim, int id) {
        return (Job) sim.world.things.get(id);
    }

    private static void parser() {
        Simulation sim = new Simulation("job Repair 8 2 1.5 mechanic // legacy dock ID\n" + PORT);
        SeaPort port = sim.world.ports.getFirst();
        check(port.getName().equals("Harbor"), "first record and forward link");
        check(port.compareTo(port) == 0 && port.compareTo(port.docks.getFirst()) < 0, "natural order");
        check(port.docks.getFirst().getShip().getJobs().getFirst() == job(sim,8), "dock parent");
        check(((CargoShip)port.ships.getFirst()).getCargoVolume() == 20, "cargo field order");
        check(((PassengerShip)port.ships.getLast()).getNumberOfPassengers() == 85, "liner field order");
        check(port.docks.getLast().getShip() == null && port.queue.isEmpty(), "skip ships with no work");

        for (String bad : List.of("person A 1 1 welder", "dock Orphan 9 99", "job Bad 9 3 1",
                "job Bad 9 88 1", "job Bad 9 4 NaN", "job Bad 9 4 0", "job Bad 9 4 -1",
                "cship Bad 9 2 1 2 3 4 5 6 7", "pship Bad 9 1 1", "person NoSkill 8 1",
                "port X 2 0 extra", "bad record")) {
            try {
                new Simulation(PORT + bad);
                throw new AssertionError("Accepted " + bad);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().startsWith("Line " + (PORT.lines().count() + 1) + " "), "line number for " + bad);
            }
        }
    }

    private static void resources() {
        Simulation sim = new Simulation(PORT + """
            job Service 8 4 0.25 mechanic
            job Repair 9 5 1 welder mechanic
            job Paint 10 5 1 painter
            job Weld 11 5 1 welder welder
            """);
        SeaPort port = sim.world.ports.getFirst();
        check(job(sim,8).status == RUNNING && job(sim,9).status == WAITING, "crew contention");
        check(port.crew.people.getLast().assignment == null, "no partial assignment");
        check(job(sim,10).status == BLOCKED && job(sim,11).status == BLOCKED, "missing and repeated skills");
        sim.advance(249);
        check(job(sim,8).remaining == 1, "preserve fractional seconds");
        sim.advance(501);
        check(job(sim,8).status == COMPLETED && job(sim,9).remaining == 500, "tick crosses handoff");
        check(job(sim,9).workers.size() == 2, "complete crew");
        sim.control(9,"pause");
        sim.advance(5000);
        check(job(sim,9).remaining == 500 && job(sim,9).workers.size() == 2, "paused job holds workers");
        sim.control(9,"resume");
        sim.paused = true;
        sim.advance(5000);
        check(sim.elapsed == 750, "global pause");
        sim.paused = false;
        sim.control(9,"cancel");
        check(job(sim,9).status == CANCELLED && job(sim,9).remaining == 500, "no false completion");
        check(port.crew.people.stream().allMatch(p -> p.assignment == null), "all workers released");
        check(sim.complete() && port.docks.stream().allMatch(d -> d.getShip() == null), "final departure");
    }

    private static void queue() {
        Simulation sim = new Simulation(PORT + """
            cship Third 8 1 10 10 10 10 0 0 0
            cship Fourth 9 1 10 10 10 10 0 0 0
            cship Fifth 10 1 10 10 10 10 0 0 0
            job First 11 4 1
            job Second 12 5 1
            job Third 13 8 1
            job Fourth 14 9 1
            job Fifth 15 10 1
            """);
        SeaPort port = sim.world.ports.getFirst();
        check(port.queue.size() == 3 && job(sim,12).status == RUNNING, "fill initially empty dock");
        sim.control(14,"cancel");
        check(port.queue.size() == 2 && job(sim,14).workers.isEmpty(), "cancel while queued");
        sim.advance(1000);
        check(port.docks.getFirst().getShip().getIndex() == 8, "FIFO first");
        check(port.docks.getLast().getShip().getIndex() == 10, "FIFO second");
        check(port.ships.getFirst().getDock() == null, "clear departed ship link");
        sim.advance(9999);
        check(sim.complete() && sim.elapsed == 2000, "stop at final event");
    }

    private static void isolation() {
        Simulation sim = new Simulation(PORT + """
            port Other 8 0
            cship Other 9 8 1 1 1 1 1 1 1
            person Extra 10 8 welder
            job Unreachable 11 9 1
            job Local 12 4 1 welder welder
            """);
        check(job(sim,11).status == BLOCKED && job(sim,12).status == BLOCKED, "workers never cross ports");
        check(sim.complete(), "no dock or insufficient skill cannot hang the run");
    }

    private static HttpResponse<String> send(HttpClient client, String base, String path,
            String body, String revision) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(base + path));
        if (body != null) {
            request.POST(HttpRequest.BodyPublishers.ofString(body));
            if (revision != null) request.header("Origin", base).header("X-World",revision);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /** Exercise the packaged assets, upload boundaries and stale-tab protection. */
    private static void server() throws Exception {
        var server = SeaPortProgram.start(0);
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        try (var client = HttpClient.newHttpClient()) {
            for (String path : List.of("/", "/app.js", "/harbor.js", "/style.css", "/icon.svg", "/sample.txt"))
                check(send(client,base,path,null,null).statusCode() == 200, "serve " + path);
            check(send(client,base,"/load",PORT,null).statusCode() == 403, "reject missing origin");
            check(send(client,base,"/load","x".repeat(262145),"1").statusCode() == 413, "upload limit");
            check(send(client,base,"/load","port Bad","1").statusCode() == 400, "reject invalid world");
            check(send(client,base,"/state",null,null).body().contains("Baltimore"), "retain old world");
            check(send(client,base,"/load",PORT,"1").body().contains("Harbor"), "load new world");
            check(send(client,base,"/reset","","1").statusCode() == 400, "stale revision");
            check(send(client,base,"/reset","","2").body().contains("Harbor"), "reset uploaded file");
            check(send(client,base,"/sample","","3").body().contains("Baltimore"), "restore example");
            String sample = send(client,base,"/sample.txt",null,null).body();
            Simulation run = new Simulation(sample);
            run.advance(90_000);
            check(run.world.ports.getFirst().docks.getFirst().getShip().getName().equals("Atlas"), "sample handoff");
            run.advance(600_000);
            check(run.complete(), "full sample run");
        } finally {
            server.stop(0);
        }
    }

    public static void main(String[] args) throws Exception {
        parser();
        resources();
        queue();
        isolation();
        server();
        System.out.println("SeaPort passed " + assertions + " checks.");
    }
}
