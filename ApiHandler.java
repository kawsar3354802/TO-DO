package todo.http;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import todo.model.TodoItem;
import todo.storage.TodoRepository;
import todo.util.JsonUtil;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST API handler for /api/todos and /api/stats.
 */
public class ApiHandler implements HttpHandler {
    private static final int MAX_BODY_BYTES = 1024 * 1024; // 1 MB
    private final TodoRepository repository;

    public ApiHandler(TodoRepository repository) {
        this.repository = repository;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = exchange.getRequestURI().getPath();
        String query = exchange.getRequestURI().getRawQuery();

        addCommonHeaders(exchange.getResponseHeaders());

        if ("OPTIONS".equals(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        try {
            if ("/api/stats".equals(path)) {
                if ("GET".equals(method)) {
                    sendJson(exchange, 200, JsonUtil.mapToJson(repository.getStats()));
                } else {
                    sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
                return;
            }

            if ("/api/todos".equals(path) || "/api/todos/".equals(path)) {
                handleCollection(exchange, method, query);
                return;
            }

            if ("/api/todos/completed".equals(path)) {
                if ("DELETE".equals(method)) {
                    int deleted = repository.deleteCompleted();
                    Map<String, Object> response = new LinkedHashMap<>();
                    response.put("deleted", deleted);
                    sendJson(exchange, 200, JsonUtil.mapToJson(response));
                } else {
                    sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
                }
                return;
            }

            if (path.startsWith("/api/todos/")) {
                handleSingleResource(exchange, method, path.substring("/api/todos/".length()));
                return;
            }

            sendJson(exchange, 404, JsonUtil.errorJson("Endpoint not found"));
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, JsonUtil.errorJson(e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500, JsonUtil.errorJson("Internal server error"));
        }
    }

    private void handleCollection(HttpExchange exchange, String method, String rawQuery) throws IOException {
        switch (method) {
            case "GET" -> {
                Map<String, String> params = parseQueryParams(rawQuery);
                List<TodoItem> todos = repository.findAll(
                        params.get("status"),
                        params.get("priority"),
                        params.get("category"),
                        params.get("q"),
                        params.get("sort")
                );
                sendJson(exchange, 200, JsonUtil.todoListToJson(todos));
            }
            case "POST" -> {
                String body = readBody(exchange);
                Map<String, Object> payload = JsonUtil.parseObject(body);
                String title = JsonUtil.getString(payload, "title", "");
                String description = JsonUtil.getString(payload, "description", "");
                String priority = JsonUtil.getString(payload, "priority", "MEDIUM");
                String category = JsonUtil.getString(payload, "category", "General");
                String dueDate = JsonUtil.getString(payload, "dueDate", "");

                TodoItem created = repository.create(title, description, priority, category, dueDate);
                sendJson(exchange, 201, JsonUtil.todoToJson(created));
            }
            default -> sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
        }
    }

    private void handleSingleResource(HttpExchange exchange, String method, String remainder) throws IOException {
        String[] parts = remainder.split("/");
        if (parts.length == 0 || parts[0].isBlank()) {
            sendJson(exchange, 400, JsonUtil.errorJson("Invalid task ID"));
            return;
        }

        long id;
        try {
            id = Long.parseLong(parts[0]);
        } catch (NumberFormatException e) {
            sendJson(exchange, 400, JsonUtil.errorJson("Task ID must be a number"));
            return;
        }

        // Handle POST or PATCH /api/todos/{id}/toggle
        if (parts.length == 2 && "toggle".equals(parts[1])) {
            if ("PATCH".equals(method) || "POST".equals(method)) {
                Optional<TodoItem> toggled = repository.toggleCompleted(id);
                if (toggled.isPresent()) {
                    sendJson(exchange, 200, JsonUtil.todoToJson(toggled.get()));
                } else {
                    sendJson(exchange, 404, JsonUtil.errorJson("Task not found"));
                }
            } else {
                sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
            }
            return;
        }

        if (parts.length > 1) {
            sendJson(exchange, 404, JsonUtil.errorJson("Endpoint not found"));
            return;
        }

        switch (method) {
            case "GET" -> {
                Optional<TodoItem> found = repository.findById(id);
                if (found.isPresent()) {
                    sendJson(exchange, 200, JsonUtil.todoToJson(found.get()));
                } else {
                    sendJson(exchange, 404, JsonUtil.errorJson("Task not found"));
                }
            }
            case "PUT", "PATCH" -> {
                String body = readBody(exchange);
                Map<String, Object> updates = JsonUtil.parseObject(body);
                Optional<TodoItem> updated = repository.update(id, updates);
                if (updated.isPresent()) {
                    sendJson(exchange, 200, JsonUtil.todoToJson(updated.get()));
                } else {
                    sendJson(exchange, 404, JsonUtil.errorJson("Task not found"));
                }
            }
            case "DELETE" -> {
                boolean deleted = repository.delete(id);
                if (deleted) {
                    exchange.sendResponseHeaders(204, -1);
                    exchange.close();
                } else {
                    sendJson(exchange, 404, JsonUtil.errorJson("Task not found"));
                }
            }
            default -> sendJson(exchange, 405, JsonUtil.errorJson("Method not allowed"));
        }
    }

    private static void addCommonHeaders(Headers headers) {
        headers.set("Content-Type", "application/json; charset=UTF-8");
        headers.set("Cache-Control", "no-store");
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static String readBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            byte[] bytes = is.readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) {
                throw new IllegalArgumentException("Request body too large");
            }
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private static void sendJson(HttpExchange exchange, int statusCode, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static Map<String, String> parseQueryParams(String rawQuery) {
        Map<String, String> map = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return map;
        }
        for (String pair : rawQuery.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(key, val);
            }
        }
        return map;
    }
}
