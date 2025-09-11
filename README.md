# MCP Start - Java WebSocket JSON-RPC Server

A Spring Boot application that provides SQLite database tools via WebSocket JSON-RPC, designed for cloud-based AI agent communication.

## Features

- **Java 24** with Spring Boot 3.5.4
- **WebSocket JSON-RPC** communication for cloud-based agents
- **Spring AI** integration for tool management
- **SQLite** database querying tools
- **Functional programming** approach (no OOP over-engineering)

## Architecture

The application uses WebSocket communication with JSON-RPC 2.0 protocol instead of the traditional MCP stdio transport, making it suitable for cloud deployment where agents can connect remotely.

### Components

- `McpStartApplication` - Main Spring Boot application
- `WebSocketConfig` - WebSocket configuration
- `JsonRpcController` - Handles JSON-RPC requests via WebSocket
- `McpToolService` - Manages tool operations
- `SqliteTools` - SQLite database tools with Spring AI annotations

## Getting Started

### Prerequisites

- Java 24
- Gradle 8.x
- SQLite database file

### Configuration

Update `application.properties` with your SQLite database path:

```properties
spring.datasource.url=jdbc:sqlite:/path/to/your/database.sqlite
```

### Running the Application

```bash
./gradlew bootRun
```

The server will start on port 8080 with WebSocket endpoint at `/ws`.

## WebSocket JSON-RPC API

### Connection

Connect to WebSocket endpoint: `ws://localhost:8080/ws`

### Available Methods

#### 1. List Tools

Request:
```json
{
  "jsonrpc": "2.0",
  "id": "1",
  "method": "tools/list",
  "params": null
}
```

Response:
```json
{
  "jsonrpc": "2.0",
  "id": "1",
  "result": [
    {
      "name": "get_sqlite_schema",
      "description": "Return a concise schema of the SQLite database...",
      "inputSchema": {...}
    },
    {
      "name": "query_sqlite",
      "description": "Execute a safe, single-statement, read-only SELECT query...",
      "inputSchema": {...}
    }
  ]
}
```

#### 2. Call Tool

Request:
```json
{
  "jsonrpc": "2.0",
  "id": "2",
  "method": "tools/call",
  "params": {
    "name": "get_sqlite_schema",
    "arguments": null
  }
}
```

### Available Tools

#### get_sqlite_schema
Returns the database schema (tables and columns) excluding SQLite internal tables.

#### query_sqlite
Executes read-only SELECT queries with automatic LIMIT 1000. Supports safe SQL validation.

Example:
```json
{
  "jsonrpc": "2.0",
  "id": "3",
  "method": "tools/call",
  "params": {
    "name": "query_sqlite",
    "arguments": {
      "sql": "SELECT * FROM users LIMIT 10"
    }
  }
}
```

## Client Integration

### JavaScript Example

```javascript
const socket = new WebSocket('ws://localhost:8080/ws');

socket.onopen = function() {
    // Subscribe to responses
    socket.send(JSON.stringify({
        destination: '/app/rpc',
        body: JSON.stringify({
            jsonrpc: "2.0",
            id: "1",
            method: "tools/list",
            params: null
        })
    }));
};

socket.onmessage = function(event) {
    const response = JSON.parse(event.data);
    console.log('Received:', response);
};
```

### Python Example

```python
import websocket
import json

def on_message(ws, message):
    response = json.loads(message)
    print(f"Received: {response}")

def on_open(ws):
    request = {
        "jsonrpc": "2.0",
        "id": "1",
        "method": "tools/list",
        "params": None
    }
    ws.send(json.dumps(request))

ws = websocket.WebSocketApp("ws://localhost:8080/ws",
                          on_open=on_open,
                          on_message=on_message)
ws.run_forever()
```

## Development

### Building

```bash
./gradlew build
```

### Testing

```bash
./gradlew test
```

## Security Considerations

- The application validates SQL queries to prevent malicious operations
- Only read-only SELECT statements are allowed
- Automatic LIMIT enforcement prevents large result sets
- WebSocket CORS is configured for development (should be restricted in production)

## Deployment

This application is designed for cloud deployment where AI agents can connect remotely via WebSocket. Consider:

- Using a reverse proxy (nginx) for WebSocket termination
- Implementing authentication/authorization
- Configuring proper CORS policies
- Using SSL/TLS for secure WebSocket connections (WSS)
- Setting up monitoring and logging

## License

This project follows the same license as the original MCP Start project.
