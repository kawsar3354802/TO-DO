package todo.model;

import java.time.Instant;
import java.time.LocalDate;

public class TodoItem {
    private long id;
    private String title;
    private String description;
    private boolean completed;
    private String priority; // LOW, MEDIUM, HIGH
    private String category;
    private String dueDate;  // ISO-8601 date YYYY-MM-DD or ""
    private String createdAt;
    private String updatedAt;

    public TodoItem() {
        this.title = "";
        this.description = "";
        this.completed = false;
        this.priority = "MEDIUM";
        this.category = "General";
        this.dueDate = "";
        String now = Instant.now().toString();
        this.createdAt = now;
        this.updatedAt = now;
    }

    public TodoItem(long id, String title, String description, boolean completed,
                    String priority, String category, String dueDate,
                    String createdAt, String updatedAt) {
        this.id = id;
        this.title = title != null ? title : "";
        this.description = description != null ? description : "";
        this.completed = completed;
        this.priority = normalizePriority(priority);
        this.category = (category != null && !category.isBlank()) ? category.trim() : "General";
        this.dueDate = dueDate != null ? dueDate.trim() : "";
        String now = Instant.now().toString();
        this.createdAt = (createdAt != null && !createdAt.isBlank()) ? createdAt : now;
        this.updatedAt = (updatedAt != null && !updatedAt.isBlank()) ? updatedAt : now;
    }

    public static String normalizePriority(String priority) {
        if (priority == null || priority.isBlank()) {
            return "MEDIUM";
        }
        String upper = priority.trim().toUpperCase();
        return switch (upper) {
            case "LOW", "MEDIUM", "HIGH" -> upper;
            default -> "MEDIUM";
        };
    }

    public boolean isOverdue() {
        if (completed || dueDate == null || dueDate.isBlank()) {
            return false;
        }
        try {
            return LocalDate.parse(dueDate).isBefore(LocalDate.now());
        } catch (Exception e) {
            return false;
        }
    }

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title != null ? title.trim() : "";
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description != null ? description.trim() : "";
    }

    public boolean isCompleted() {
        return completed;
    }

    public void setCompleted(boolean completed) {
        this.completed = completed;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = normalizePriority(priority);
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = (category != null && !category.isBlank()) ? category.trim() : "General";
    }

    public String getDueDate() {
        return dueDate;
    }

    public void setDueDate(String dueDate) {
        this.dueDate = dueDate != null ? dueDate.trim() : "";
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }
}
