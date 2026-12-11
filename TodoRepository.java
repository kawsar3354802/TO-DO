package todo.storage;

import todo.model.TodoItem;
import todo.util.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe repository persisting tasks to a local JSON file.
 */
public class TodoRepository {
    private final Path storageFile;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final List<TodoItem> items = new ArrayList<>();
    private long nextId = 1;

    public TodoRepository(Path storageFile) {
        this.storageFile = storageFile;
        load();
    }

    @SuppressWarnings("unchecked")
    private void load() {
        lock.writeLock().lock();
        try {
            if (!Files.exists(storageFile)) {
                seedInitialTasks();
                saveInternal();
                return;
            }
            String content = Files.readString(storageFile, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                return;
            }
            List<Object> rawList = JsonUtil.parseArray(content);
            long maxId = 0;
            items.clear();
            for (Object elem : rawList) {
                if (elem instanceof Map<?, ?> rawMap) {
                    Map<String, Object> m = (Map<String, Object>) rawMap;
                    long id = JsonUtil.getLong(m, "id", ++maxId);
                    if (id > maxId) {
                        maxId = id;
                    }
                    TodoItem item = new TodoItem(
                            id,
                            JsonUtil.getString(m, "title", ""),
                            JsonUtil.getString(m, "description", ""),
                            JsonUtil.getBoolean(m, "completed", false),
                            JsonUtil.getString(m, "priority", "MEDIUM"),
                            JsonUtil.getString(m, "category", "General"),
                            JsonUtil.getString(m, "dueDate", ""),
                            JsonUtil.getString(m, "createdAt", Instant.now().toString()),
                            JsonUtil.getString(m, "updatedAt", Instant.now().toString())
                    );
                    items.add(item);
                }
            }
            nextId = maxId + 1;
        } catch (Exception e) {
            System.err.println("Warning: Could not read " + storageFile + " (" + e.getMessage() + "). Starting fresh.");
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void seedInitialTasks() {
        String now = Instant.now().toString();
        String today = LocalDate.now().toString();
        String tomorrow = LocalDate.now().plusDays(1).toString();

        items.add(new TodoItem(
                nextId++,
                "Welcome to TaskFlow Java To-Do",
                "Add tasks with priority levels, categories, and due dates. Everything is saved automatically on your Java server.",
                false,
                "HIGH",
                "Personal",
                today,
                now,
                now
        ));
        items.add(new TodoItem(
                nextId++,
                "Try filtering and searching tasks",
                "Use the status pills, priority selector, category filter, or press '/' to jump straight into search.",
                false,
                "MEDIUM",
                "Work",
                tomorrow,
                now,
                now
        ));
        items.add(new TodoItem(
                nextId++,
                "Mark a task as completed",
                "Click the checkbox on any task card to toggle its completion state and watch your progress update.",
                true,
                "LOW",
                "General",
                "",
                now,
                now
        ));
    }

    private void saveInternal() {
        try {
            Path parent = storageFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tempFile = storageFile.resolveSibling(storageFile.getFileName() + ".tmp");
            String json = JsonUtil.todoListToJson(items);
            Files.writeString(tempFile, json, StandardCharsets.UTF_8);
            Files.move(tempFile, storageFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new RuntimeException("Failed to persist tasks to " + storageFile, e);
        }
    }

    public List<TodoItem> findAll(String status, String priority, String category, String query, String sort) {
        lock.readLock().lock();
        try {
            String normalizedStatus = status != null ? status.trim().toLowerCase(Locale.ROOT) : "all";
            String normalizedPriority = priority != null ? priority.trim().toUpperCase(Locale.ROOT) : "";
            String normalizedCategory = category != null ? category.trim().toLowerCase(Locale.ROOT) : "";
            String normalizedQuery = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
            String normalizedSort = sort != null ? sort.trim().toLowerCase(Locale.ROOT) : "newest";

            List<TodoItem> result = new ArrayList<>();
            for (TodoItem item : items) {
                if ("active".equals(normalizedStatus) && item.isCompleted()) {
                    continue;
                }
                if ("completed".equals(normalizedStatus) && !item.isCompleted()) {
                    continue;
                }
                if (!normalizedPriority.isEmpty() && !"ALL".equals(normalizedPriority)
                        && !item.getPriority().equalsIgnoreCase(normalizedPriority)) {
                    continue;
                }
                if (!normalizedCategory.isEmpty() && !"all".equals(normalizedCategory)
                        && !item.getCategory().toLowerCase(Locale.ROOT).equals(normalizedCategory)) {
                    continue;
                }
                if (!normalizedQuery.isEmpty()) {
                    boolean matchesTitle = item.getTitle().toLowerCase(Locale.ROOT).contains(normalizedQuery);
                    boolean matchesDesc = item.getDescription().toLowerCase(Locale.ROOT).contains(normalizedQuery);
                    boolean matchesCat = item.getCategory().toLowerCase(Locale.ROOT).contains(normalizedQuery);
                    if (!matchesTitle && !matchesDesc && !matchesCat) {
                        continue;
                    }
                }
                result.add(copyOf(item));
            }

            switch (normalizedSort) {
                case "oldest" -> result.sort(Comparator.comparingLong(TodoItem::getId));
                case "priority" -> result.sort(Comparator
                        .comparingInt((TodoItem t) -> priorityRank(t.getPriority()))
                        .thenComparing(TodoItem::isCompleted)
                        .thenComparingLong(t -> -t.getId()));
                case "duedate" -> result.sort(Comparator
                        .comparing((TodoItem t) -> t.getDueDate().isBlank() ? "9999-12-31" : t.getDueDate())
                        .thenComparingLong(t -> -t.getId()));
                default -> result.sort(Comparator
                        .comparing(TodoItem::isCompleted)
                        .thenComparingLong(t -> -t.getId()));
            }
            return result;
        } finally {
            lock.readLock().unlock();
        }
    }

    private static int priorityRank(String priority) {
        return switch (priority) {
            case "HIGH" -> 0;
            case "MEDIUM" -> 1;
            default -> 2;
        };
    }

    public Optional<TodoItem> findById(long id) {
        lock.readLock().lock();
        try {
            return items.stream()
                    .filter(t -> t.getId() == id)
                    .findFirst()
                    .map(TodoRepository::copyOf);
        } finally {
            lock.readLock().unlock();
        }
    }

    public TodoItem create(String title, String description, String priority, String category, String dueDate) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Task title is required");
        }
        if (dueDate != null && !dueDate.isBlank()) {
            validateDate(dueDate.trim());
        }
        lock.writeLock().lock();
        try {
            String now = Instant.now().toString();
            TodoItem item = new TodoItem(
                    nextId++,
                    title.trim(),
                    description != null ? description.trim() : "",
                    false,
                    priority,
                    category,
                    dueDate,
                    now,
                    now
            );
            items.add(item);
            saveInternal();
            return copyOf(item);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Optional<TodoItem> update(long id, Map<String, Object> updates) {
        lock.writeLock().lock();
        try {
            for (TodoItem item : items) {
                if (item.getId() == id) {
                    if (updates.containsKey("title")) {
                        String newTitle = JsonUtil.getString(updates, "title", "").trim();
                        if (newTitle.isEmpty()) {
                            throw new IllegalArgumentException("Task title cannot be empty");
                        }
                        item.setTitle(newTitle);
                    }
                    if (updates.containsKey("description")) {
                        item.setDescription(JsonUtil.getString(updates, "description", ""));
                    }
                    if (updates.containsKey("completed")) {
                        item.setCompleted(JsonUtil.getBoolean(updates, "completed", item.isCompleted()));
                    }
                    if (updates.containsKey("priority")) {
                        item.setPriority(JsonUtil.getString(updates, "priority", item.getPriority()));
                    }
                    if (updates.containsKey("category")) {
                        item.setCategory(JsonUtil.getString(updates, "category", item.getCategory()));
                    }
                    if (updates.containsKey("dueDate")) {
                        String due = JsonUtil.getString(updates, "dueDate", "").trim();
                        if (!due.isEmpty()) {
                            validateDate(due);
                        }
                        item.setDueDate(due);
                    }
                    item.setUpdatedAt(Instant.now().toString());
                    saveInternal();
                    return Optional.of(copyOf(item));
                }
            }
            return Optional.empty();
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Optional<TodoItem> toggleCompleted(long id) {
        lock.writeLock().lock();
        try {
            for (TodoItem item : items) {
                if (item.getId() == id) {
                    item.setCompleted(!item.isCompleted());
                    item.setUpdatedAt(Instant.now().toString());
                    saveInternal();
                    return Optional.of(copyOf(item));
                }
            }
            return Optional.empty();
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean delete(long id) {
        lock.writeLock().lock();
        try {
            boolean removed = items.removeIf(t -> t.getId() == id);
            if (removed) {
                saveInternal();
            }
            return removed;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public int deleteCompleted() {
        lock.writeLock().lock();
        try {
            int before = items.size();
            items.removeIf(TodoItem::isCompleted);
            int removed = before - items.size();
            if (removed > 0) {
                saveInternal();
            }
            return removed;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public Map<String, Object> getStats() {
        lock.readLock().lock();
        try {
            int total = items.size();
            int completed = 0;
            int overdue = 0;
            int highPriorityActive = 0;
            List<String> categories = new ArrayList<>();

            for (TodoItem item : items) {
                if (item.isCompleted()) {
                    completed++;
                } else {
                    if (item.isOverdue()) {
                        overdue++;
                    }
                    if ("HIGH".equals(item.getPriority())) {
                        highPriorityActive++;
                    }
                }
                if (!categories.contains(item.getCategory())) {
                    categories.add(item.getCategory());
                }
            }
            categories.sort(String.CASE_INSENSITIVE_ORDER);

            Map<String, Object> stats = new LinkedHashMap<>();
            stats.put("total", total);
            stats.put("active", total - completed);
            stats.put("completed", completed);
            stats.put("overdue", overdue);
            stats.put("highPriorityActive", highPriorityActive);
            stats.put("categories", categories);
            return stats;
        } finally {
            lock.readLock().unlock();
        }
    }

    private static void validateDate(String dueDate) {
        try {
            LocalDate.parse(dueDate);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid due date format (expected YYYY-MM-DD)");
        }
    }

    private static TodoItem copyOf(TodoItem src) {
        return new TodoItem(
                src.getId(),
                src.getTitle(),
                src.getDescription(),
                src.isCompleted(),
                src.getPriority(),
                src.getCategory(),
                src.getDueDate(),
                src.getCreatedAt(),
                src.getUpdatedAt()
        );
    }
}
