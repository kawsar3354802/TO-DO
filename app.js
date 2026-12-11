(() => {
    "use strict";

    const state = {
        status: "all",
        priority: "ALL",
        category: "all",
        sort: "newest",
        query: "",
        todos: []
    };

    const el = {
        createForm: document.getElementById("createForm"),
        titleInput: document.getElementById("titleInput"),
        descriptionInput: document.getElementById("descriptionInput"),
        priorityInput: document.getElementById("priorityInput"),
        categoryInput: document.getElementById("categoryInput"),
        dueDateInput: document.getElementById("dueDateInput"),

        statusTabs: document.querySelectorAll(".status-tabs .tab"),
        searchInput: document.getElementById("searchInput"),
        priorityFilter: document.getElementById("priorityFilter"),
        categoryFilter: document.getElementById("categoryFilter"),
        sortSelect: document.getElementById("sortSelect"),
        clearCompletedBtn: document.getElementById("clearCompletedBtn"),

        todoList: document.getElementById("todoList"),
        emptyState: document.getElementById("emptyState"),
        emptyTitle: document.getElementById("emptyTitle"),
        emptyDesc: document.getElementById("emptyDesc"),

        statTotal: document.getElementById("statTotal"),
        statActive: document.getElementById("statActive"),
        statCompleted: document.getElementById("statCompleted"),
        statOverdue: document.getElementById("statOverdue"),
        progressText: document.getElementById("progressText"),
        progressFill: document.getElementById("progressFill"),
        serverStatus: document.getElementById("serverStatus"),

        editModal: document.getElementById("editModal"),
        editForm: document.getElementById("editForm"),
        editId: document.getElementById("editId"),
        editTitle: document.getElementById("editTitle"),
        editDescription: document.getElementById("editDescription"),
        editPriority: document.getElementById("editPriority"),
        editCategory: document.getElementById("editCategory"),
        editDueDate: document.getElementById("editDueDate"),
        editCompleted: document.getElementById("editCompleted"),
        closeModalBtn: document.getElementById("closeModalBtn"),
        cancelEditBtn: document.getElementById("cancelEditBtn"),

        themeToggle: document.getElementById("themeToggle"),
        themeIconSun: document.getElementById("themeIconSun"),
        themeIconMoon: document.getElementById("themeIconMoon"),
        toastContainer: document.getElementById("toastContainer")
    };

    // Theme handling
    function initTheme() {
        const saved = localStorage.getItem("taskflow-theme");
        const prefersDark = window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;
        applyTheme(saved || (prefersDark ? "dark" : "light"));
    }

    function applyTheme(theme) {
        document.documentElement.setAttribute("data-theme", theme);
        localStorage.setItem("taskflow-theme", theme);
        const isDark = theme === "dark";
        el.themeIconSun.classList.toggle("hidden", !isDark);
        el.themeIconMoon.classList.toggle("hidden", isDark);
    }

    el.themeToggle.addEventListener("click", () => {
        const current = document.documentElement.getAttribute("data-theme") || "light";
        applyTheme(current === "dark" ? "light" : "dark");
    });

    // API helper
    async function api(path, options = {}) {
        const res = await fetch(path, {
            headers: { "Content-Type": "application/json" },
            ...options
        });
        if (res.status === 204) {
            return null;
        }
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            throw new Error(data.error || `Request failed (${res.status})`);
        }
        return data;
    }

    function showToast(message, isError = false) {
        const toast = document.createElement("div");
        toast.className = "toast" + (isError ? " error" : "");
        toast.textContent = message;
        el.toastContainer.appendChild(toast);
        setTimeout(() => {
            toast.remove();
        }, 3000);
    }

    function escapeHtml(str) {
        return String(str)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function formatDueDate(dueDate, overdue, completed) {
        if (!dueDate) return "";
        const today = new Date().toISOString().slice(0, 10);
        if (!completed && overdue) {
            return `Overdue · ${dueDate}`;
        }
        if (!completed && dueDate === today) {
            return `Due today · ${dueDate}`;
        }
        return `Due ${dueDate}`;
    }

    // Load stats & tasks
    async function refreshAll() {
        try {
            const params = new URLSearchParams({
                status: state.status,
                priority: state.priority,
                category: state.category,
                sort: state.sort,
                q: state.query
            });

            const [todos, stats] = await Promise.all([
                api(`/api/todos?${params.toString()}`),
                api("/api/stats")
            ]);

            el.serverStatus.classList.remove("offline");
            state.todos = todos;
            renderStats(stats);
            renderTodos(todos);
        } catch (err) {
            el.serverStatus.classList.add("offline");
            showToast(err.message || "Could not connect to Java server", true);
        }
    }

    function renderStats(stats) {
        el.statTotal.textContent = stats.total;
        el.statActive.textContent = stats.active;
        el.statCompleted.textContent = stats.completed;
        el.statOverdue.textContent = stats.overdue;

        const pct = stats.total > 0 ? Math.round((stats.completed / stats.total) * 100) : 0;
        el.progressText.textContent = `${pct}% (${stats.completed}/${stats.total})`;
        el.progressFill.style.width = `${pct}%`;

        el.clearCompletedBtn.classList.toggle("hidden", stats.completed === 0);

        // Update category filter dropdown while preserving selection
        const categories = Array.isArray(stats.categories) ? stats.categories : [];
        const currentVal = state.category;
        el.categoryFilter.innerHTML = `<option value="all">All Categories</option>` +
            categories.map(cat => `<option value="${escapeHtml(cat)}">${escapeHtml(cat)}</option>`).join("");

        const exists = categories.some(c => c.toLowerCase() === currentVal.toLowerCase());
        el.categoryFilter.value = exists ? categories.find(c => c.toLowerCase() === currentVal.toLowerCase()) : "all";
        if (!exists && currentVal !== "all") {
            state.category = "all";
        }
    }

    function renderTodos(todos) {
        if (!todos.length) {
            el.todoList.innerHTML = "";
            el.emptyState.classList.remove("hidden");
            const isFiltered = state.status !== "all" || state.priority !== "ALL" ||
                state.category !== "all" || state.query.trim() !== "";
            el.emptyTitle.textContent = isFiltered ? "No matching tasks" : "No tasks yet";
            el.emptyDesc.textContent = isFiltered
                ? "Try adjusting your filters or search query."
                : "Add a task above to get started and organize your day.";
            return;
        }

        el.emptyState.classList.add("hidden");
        el.todoList.innerHTML = todos.map(item => {
            const priorityClass = `badge-${item.priority.toLowerCase()}`;
            const dueLabel = formatDueDate(item.dueDate, item.overdue, item.completed);
            const dueBadgeClass = (!item.completed && item.overdue) ? "badge-overdue" : "badge-date";
            const itemClasses = [
                "todo-item",
                item.completed ? "completed" : "",
                (!item.completed && item.overdue) ? "overdue" : ""
            ].filter(Boolean).join(" ");

            return `
                <article class="${itemClasses}" data-id="${item.id}">
                    <button
                        type="button"
                        class="check-btn ${item.completed ? "checked" : ""}"
                        data-action="toggle"
                        aria-label="${item.completed ? "Mark as active" : "Mark as completed"}"
                    >
                        ${item.completed ? `
                            <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
                                <polyline points="20 6 9 17 4 12"></polyline>
                            </svg>
                        ` : ""}
                    </button>
                    <div class="todo-body">
                        <h3 class="todo-title">${escapeHtml(item.title)}</h3>
                        ${item.description ? `<p class="todo-desc">${escapeHtml(item.description)}</p>` : ""}
                        <div class="todo-meta">
                            <span class="badge ${priorityClass}">${escapeHtml(item.priority)}</span>
                            <span class="badge badge-category">${escapeHtml(item.category)}</span>
                            ${dueLabel ? `<span class="badge ${dueBadgeClass}">${escapeHtml(dueLabel)}</span>` : ""}
                        </div>
                    </div>
                    <div class="todo-actions">
                        <button type="button" class="icon-btn" data-action="edit" aria-label="Edit task" title="Edit">
                            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                                <path d="M11 4H4a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7"></path>
                                <path d="M18.5 2.5a2.121 2.121 0 0 1 3 3L12 15l-4 1 1-4 9.5-9.5z"></path>
                            </svg>
                        </button>
                        <button type="button" class="icon-btn danger" data-action="delete" aria-label="Delete task" title="Delete">
                            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                                <polyline points="3 6 5 6 21 6"></polyline>
                                <path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6"></path>
                                <path d="M10 11v6"></path>
                                <path d="M14 11v6"></path>
                                <path d="M9 6V4a1 1 0 0 1 1-1h4a1 1 0 0 1 1 1v2"></path>
                            </svg>
                        </button>
                    </div>
                </article>
            `;
        }).join("");
    }

    // Create task
    el.createForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const title = el.titleInput.value.trim();
        if (!title) {
            el.titleInput.focus();
            return;
        }
        try {
            await api("/api/todos", {
                method: "POST",
                body: JSON.stringify({
                    title,
                    description: el.descriptionInput.value.trim(),
                    priority: el.priorityInput.value,
                    category: el.categoryInput.value.trim() || "General",
                    dueDate: el.dueDateInput.value
                })
            });
            el.titleInput.value = "";
            el.descriptionInput.value = "";
            el.dueDateInput.value = "";
            el.priorityInput.value = "MEDIUM";
            showToast("Task added");
            await refreshAll();
            el.titleInput.focus();
        } catch (err) {
            showToast(err.message, true);
        }
    });

    // List item actions (event delegation)
    el.todoList.addEventListener("click", async (e) => {
        const btn = e.target.closest("[data-action]");
        if (!btn) return;
        const card = btn.closest(".todo-item");
        const id = Number(card.dataset.id);
        const action = btn.dataset.action;

        if (action === "toggle") {
            try {
                await api(`/api/todos/${id}/toggle`, { method: "PATCH" });
                await refreshAll();
            } catch (err) {
                showToast(err.message, true);
            }
        } else if (action === "edit") {
            const item = state.todos.find(t => t.id === id);
            if (item) openEditModal(item);
        } else if (action === "delete") {
            try {
                await api(`/api/todos/${id}`, { method: "DELETE" });
                showToast("Task deleted");
                await refreshAll();
            } catch (err) {
                showToast(err.message, true);
            }
        }
    });

    // Edit modal
    function openEditModal(item) {
        el.editId.value = item.id;
        el.editTitle.value = item.title;
        el.editDescription.value = item.description || "";
        el.editPriority.value = item.priority || "MEDIUM";
        el.editCategory.value = item.category || "General";
        el.editDueDate.value = item.dueDate || "";
        el.editCompleted.checked = Boolean(item.completed);
        el.editModal.classList.remove("hidden");
        el.editTitle.focus();
    }

    function closeEditModal() {
        el.editModal.classList.add("hidden");
    }

    el.closeModalBtn.addEventListener("click", closeEditModal);
    el.cancelEditBtn.addEventListener("click", closeEditModal);
    el.editModal.addEventListener("click", (e) => {
        if (e.target === el.editModal) closeEditModal();
    });

    el.editForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const id = Number(el.editId.value);
        const title = el.editTitle.value.trim();
        if (!title) return;

        try {
            await api(`/api/todos/${id}`, {
                method: "PUT",
                body: JSON.stringify({
                    title,
                    description: el.editDescription.value.trim(),
                    priority: el.editPriority.value,
                    category: el.editCategory.value.trim() || "General",
                    dueDate: el.editDueDate.value,
                    completed: el.editCompleted.checked
                })
            });
            closeEditModal();
            showToast("Task updated");
            await refreshAll();
        } catch (err) {
            showToast(err.message, true);
        }
    });

    // Filters & search
    el.statusTabs.forEach(tab => {
        tab.addEventListener("click", () => {
            el.statusTabs.forEach(t => {
                t.classList.remove("active");
                t.setAttribute("aria-selected", "false");
            });
            tab.classList.add("active");
            tab.setAttribute("aria-selected", "true");
            state.status = tab.dataset.status;
            refreshAll();
        });
    });

    el.priorityFilter.addEventListener("change", () => {
        state.priority = el.priorityFilter.value;
        refreshAll();
    });

    el.categoryFilter.addEventListener("change", () => {
        state.category = el.categoryFilter.value;
        refreshAll();
    });

    el.sortSelect.addEventListener("change", () => {
        state.sort = el.sortSelect.value;
        refreshAll();
    });

    let searchTimer = null;
    el.searchInput.addEventListener("input", () => {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(() => {
            state.query = el.searchInput.value;
            refreshAll();
        }, 180);
    });

    el.clearCompletedBtn.addEventListener("click", async () => {
        try {
            const res = await api("/api/todos/completed", { method: "DELETE" });
            showToast(`Cleared ${res.deleted} completed task${res.deleted === 1 ? "" : "s"}`);
            await refreshAll();
        } catch (err) {
            showToast(err.message, true);
        }
    });

    // Keyboard shortcuts
    document.addEventListener("keydown", (e) => {
        if (e.key === "Escape" && !el.editModal.classList.contains("hidden")) {
            closeEditModal();
            return;
        }
        const activeTag = document.activeElement ? document.activeElement.tagName : "";
        if (e.key === "/" && activeTag !== "INPUT" && activeTag !== "TEXTAREA") {
            e.preventDefault();
            el.searchInput.focus();
        }
    });

    initTheme();
    refreshAll();
})();
