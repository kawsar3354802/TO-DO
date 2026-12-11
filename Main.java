package todo;

import com.sun.net.httpserver.HttpServer;
import todo.http.ApiHandler;
import todo.http.StaticFileHandler;
import todo.storage.TodoRepository;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Entry point for the TaskFlow Java Web To-Do application.
 */
public class Main {
    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);
        Path baseDir = resolveBaseDir();
        Path webDir = baseDir.resolve("web");
        Path dataFile = baseDir.resolve("data").resolve("todos.json");

        if (!Files.isDirectory(webDir)) {
            System.err.println("Error: Could not find 'web' directory at: " + webDir.toAbsolutePath());
            System.exit(1);
        }

        TodoRepository repository = new TodoRepository(dataFile);
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/api/", new ApiHandler(repository));
        server.createContext("/", new StaticFileHandler(webDir));

        ExecutorService executor = Executors.newFixedThreadPool(Math.max(4, Runtime.getRuntime().availableProcessors()));
        server.setExecutor(executor);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nShutting down TaskFlow server...");
            server.stop(1);
            executor.shutdown();
        }));

        server.start();
        System.out.println("====================================================");
        System.out.println("  TaskFlow - Java Web To-Do Application is running!");
        System.out.println("  Open in browser: http://localhost:" + port);
        System.out.println("  Data file:       " + dataFile.toAbsolutePath());
        System.out.println("  Press Ctrl+C to stop the server.");
        System.out.println("====================================================");
    }

    private static int resolvePort(String[] args) {
        if (args.length > 0) {
            try {
                int parsed = Integer.parseInt(args[0]);
                if (parsed > 0 && parsed <= 65535) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                System.err.println("Invalid port argument '" + args[0] + "', falling back to default.");
            }
        }
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            try {
                int parsed = Integer.parseInt(envPort.trim());
                if (parsed > 0 && parsed <= 65535) {
                    return parsed;
                }
            } catch (NumberFormatException ignored) {
                // ignore invalid env
            }
        }
        return DEFAULT_PORT;
    }

    private static Path resolveBaseDir() {
        Path cwd = Path.of("").toAbsolutePath().normalize();
        if (Files.isDirectory(cwd.resolve("web"))) {
            return cwd;
        }
        Path parent = cwd.getParent();
        if (parent != null && Files.isDirectory(parent.resolve("web"))) {
            return parent;
        }
        return cwd;
    }
}
