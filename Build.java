import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.tools.ToolProvider;

/**
 * Portable source launcher. Run with "java Build.java [test|port]".
 * Compile into a fresh directory so stale IDE output cannot mask errors.
 */
class Build {
    public static void main(String[] args) throws Exception {
        boolean test = args.length > 0 && args[0].equals("test");
        Path project = Path.of("cmsc335.project4");
        Path source = project.resolve("src");
        Files.createDirectories(Path.of("build"));
        Path classes = Files.createTempDirectory(Path.of("build"), "classes-");
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try (var files = Files.walk(classes)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            } catch (IOException error) {
                System.err.println("Could not clean " + classes + " — " + error.getMessage());
            }
        }));

        List<String> options = new ArrayList<>(List.of("-encoding", "UTF-8", "-Xlint:all",
            "-Werror", "-d", classes.toString()));
        for (Path root : test ? List.of(source, project.resolve("test")) : List.of(source)) {
            try (var files = Files.walk(root)) {
                files.map(Path::toString).filter(name -> name.endsWith(".java")).forEach(options::add);
            }
        }
        var compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null || Runtime.version().feature() < 21)
            throw new IllegalStateException("Install a full JDK 21 or newer.");
        if (compiler.run(null, null, null, options.toArray(String[]::new)) != 0) System.exit(1);

        // Keep source assets on the classpath for live CSS and JS edits.
        var command = new ArrayList<>(List.of(ProcessHandle.current().info().command().orElse("java"),
            "-cp", classes + File.pathSeparator + source,
            "cmsc335.project4." + (test ? "SimulationTest" : "SeaPortProgram")));
        if (!test) command.addAll(List.of(args));
        Process child = new ProcessBuilder(command).inheritIO().start();
        Runtime.getRuntime().addShutdownHook(new Thread(child::destroy));
        System.exit(child.waitFor());
    }
}
