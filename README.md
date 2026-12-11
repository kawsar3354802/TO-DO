# TaskFlow — Java Web-Based To-Do Software

A full-stack, zero-dependency web-based To-Do application built with **Java 17** (`com.sun.net.httpserver.HttpServer`) and a modern HTML/CSS/JavaScript frontend.

## Features

- **Pure Java 17 Backend**: No Maven, Gradle, or external libraries required — compiles and runs out of the box with `javac` and `java`.
- **Persistent JSON Storage**: Tasks are stored safely in `data/todos.json` using atomic file writes so data survives server restarts.
- **Full Task Management**: Create, edit, toggle completion, delete individual tasks, and clear all completed tasks.
- **Rich Metadata**: Priority levels (`LOW`, `MEDIUM`, `HIGH`), customizable categories, due dates, and automatic overdue detection.
- **Filtering, Sorting & Search**: Filter by status (`All`, `Active`, `Completed`), priority, or category; sort by default, due date, priority, or oldest; instant search (press `/` to focus).
- **Dashboard & Dark Mode**: Live task counters, completion progress bar, and light/dark theme toggle.

## Project Structure

```text
todo-web-app/
├── src/
│   └── todo/
│       ├── Main.java                 # HTTP server entry point
│       ├── model/
│       │   └── TodoItem.java         # Task data model
│       ├── storage/
│       │   └── TodoRepository.java   # Thread-safe JSON file persistence
│       ├── http/
│       │   ├── ApiHandler.java       # REST API (/api/todos, /api/stats)
│       │   └── StaticFileHandler.java# Static web asset server
│       └── util/
│           └── JsonUtil.java         # Self-contained JSON parser & serializer
├── web/
│   ├── index.html                    # Main web UI
│   ├── styles.css                    # Responsive styling & dark theme
│   └── app.js                        # Frontend state & REST API client
├── data/                             # Auto-created on first run (todos.json)
├── run.ps1                           # PowerShell build & run script
└── run.bat                           # Windows batch build & run script
```

## How to Run

### Option 1: PowerShell
```powershell
cd todo-web-app
.\run.ps1
```
To use a custom port (e.g., `9090`):
```powershell
.\run.ps1 -Port 9090
```

### Option 2: Command Prompt / Double-Click
```cmd
cd todo-web-app
run.bat
```

### Option 3: Manual `javac` & `java`
```powershell
cd todo-web-app
mkdir out
javac -encoding UTF-8 -d out src\todo\Main.java src\todo\model\TodoItem.java src\todo\util\JsonUtil.java src\todo\storage\TodoRepository.java src\todo\http\ApiHandler.java src\todo\http\StaticFileHandler.java
java -cp out todo.Main 8080
```

Then open **http://localhost:8080** in your browser.

## REST API Reference

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `GET` | `/api/todos` | List tasks (query params: `status`, `priority`, `category`, `q`, `sort`) |
| `GET` | `/api/todos/{id}` | Get a single task by ID |
| `POST` | `/api/todos` | Create a new task |
| `PUT` | `/api/todos/{id}` | Update a task |
| `PATCH` | `/api/todos/{id}/toggle` | Toggle a task's completed state |
| `DELETE` | `/api/todos/{id}` | Delete a task |
| `DELETE` | `/api/todos/completed` | Delete all completed tasks |
| `GET` | `/api/stats` | Retrieve summary counts and categories |
