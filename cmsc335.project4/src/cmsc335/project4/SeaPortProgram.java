package cmsc335.project4;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * Local browser entry point. All tabs share one in-memory world.
 * The JDK server's default executor processes requests serially, so
 * a command and its response see one consistent simulation state.
 */
public final class SeaPortProgram {
    private static final int MAX_BYTES = 256 * 1024;
    private static final Map<String, String> ASSETS = Map.of(
        "index.html", "text/html", "app.js", "text/javascript", "style.css", "text/css",
        "harbor.js", "text/javascript", "sample.txt", "text/plain", "icon.svg", "image/svg+xml");
    private final String sample;
    private String source;
    private Simulation simulation;
    private long revision;
    private long lastTick;
    private boolean started;
    private final String host;

    private SeaPortProgram(int port) throws IOException {
        host = "127.0.0.1:" + port;
        sample = resource("sample.txt");
        load(sample);
    }

    private static String resource(String name) throws IOException {
        try (InputStream file = SeaPortProgram.class.getResourceAsStream("/web/" + name)) {
            if (file == null) throw new IOException("Missing web resource " + name);
            return new String(file.readAllBytes(), UTF_8);
        }
    }

    private void load(String text) {
        // Parse before assignment. A rejected upload leaves the current run intact.
        simulation = new Simulation(text);
        source = text;
        revision++;
        lastTick = System.nanoTime();
    }

    /**
     * Keep the sample at time zero until the first browser request for state.
     * Subsequent requests catch up using monotonic time, including background
     * tabs. A speed change is applied only after accounting for the old speed.
     */
    private void tick() {
        if (!started) {
            started = true;
            lastTick = System.nanoTime();
            return;
        }
        long millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - lastTick);
        lastTick += TimeUnit.MILLISECONDS.toNanos(millis);
        simulation.advance(millis * simulation.speed);
    }

    /** Revisions prevent a stale tab from controlling new jobs with reused IDs. */
    private void command(String route, String body, String version) {
        if (!Long.toString(revision).equals(version))
            throw new IllegalArgumentException("World changed in another tab. Try again.");
        switch (route) {
            case "load" -> load(body);
            case "sample" -> load(sample);
            case "reset" -> load(source);
            case "pause" -> simulation.paused = true;
            case "resume" -> simulation.paused = false;
            case "speed" -> {
                if (!Set.of("1", "2", "5", "10").contains(body))
                    throw new IllegalArgumentException("Invalid speed.");
                simulation.speed = Integer.parseInt(body);
            }
            case "job" -> {
                if (!body.matches("(pause|resume|cancel) [0-9]{1,10}"))
                    throw new IllegalArgumentException("Invalid job command.");
                String[] parts = body.split(" ");
                simulation.control(Integer.parseInt(parts[1]), parts[0]);
            }
            default -> throw new IllegalArgumentException("Unknown command.");
        }
    }

    private void handle(HttpExchange request) throws IOException {
        try (request) {
            Headers headers = request.getRequestHeaders();
            String route = request.getRequestURI().getPath().substring(1);
            boolean read = request.getRequestMethod().equals("GET");
            // Bind and validate loopback explicitly. Browser writes require a
            // same-origin fetch with a custom header. No CORS permissions.
            if (!host.equals(headers.getFirst("Host"))) {
                reply(request, 403, "text/plain", "Invalid host.");
                return;
            }
            if (route.isEmpty()) route = "index.html";
            if (read && ASSETS.containsKey(route)) {
                reply(request, 200, ASSETS.get(route), resource(route));
                return;
            }
            if (read && !route.equals("state")) {
                reply(request, 404, "text/plain", "Unknown resource.");
                return;
            }
            if (!read && (!request.getRequestMethod().equals("POST")
                    || !("http://" + host).equals(headers.getFirst("Origin")))) {
                reply(request, 403, "text/plain", "Use the local SeaPort page.");
                return;
            }
            try {
                if (!read) {
                    byte[] bytes = request.getRequestBody().readNBytes(MAX_BYTES + 1);
                    if (bytes.length > MAX_BYTES) {
                        reply(request, 413, "text/plain", "World files must be at most 256 KiB.");
                        return;
                    }
                    String body = UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                    tick();
                    command(route, body, headers.getFirst("X-World"));
                } else {
                    tick();
                }
                reply(request, 200, "application/json", Snapshot.render(simulation, revision));
            } catch (CharacterCodingException e) {
                reply(request, 400, "text/plain", "Use a UTF-8 world file.");
            } catch (IllegalArgumentException e) {
                reply(request, 400, "text/plain", e.getMessage());
            }
        }
    }

    private static void reply(HttpExchange request, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(UTF_8);
        Headers headers = request.getResponseHeaders();
        headers.set("Content-Type", type + "; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Content-Security-Policy", "default-src 'self'; frame-ancestors 'none'; object-src 'none'");
        request.sendResponseHeaders(status, bytes.length);
        request.getResponseBody().write(bytes);
    }

    /** Use port zero to let the OS select a free port for local tests. */
    static HttpServer start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        SeaPortProgram app = new SeaPortProgram(server.getAddress().getPort());
        server.createContext("/", app::handle);
        server.start();
        return server;
    }

    public static void main(String[] args) throws IOException {
        int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
        HttpServer server = start(port);
        System.out.println("Open http://127.0.0.1:" + server.getAddress().getPort() + "/   (Ctrl+C to stop)");
    }
}
