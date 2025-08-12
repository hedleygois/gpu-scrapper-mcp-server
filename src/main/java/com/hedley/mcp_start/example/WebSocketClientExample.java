package com.hedley.mcp_start.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.model.JsonRpcRequest;
import com.hedley.mcp_start.model.JsonRpcResponse;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Example of how to connect to the WebSocket JSON-RPC server
 * This is for demonstration purposes - actual clients would be in separate applications
 */
@Component
public class WebSocketClientExample {

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Example JSON-RPC request to list available tools
     */
    public String createListToolsRequest() {
        JsonRpcRequest request = new JsonRpcRequest("2.0", "1", "tools/list", null);
        try {
            return objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize request", e);
        }
    }

    /**
     * Example JSON-RPC request to call a tool
     */
    public String createToolCallRequest(String toolName, Object arguments) {
        Map<String, Object> params = Map.of("name", toolName, "arguments", arguments);
        JsonRpcRequest request = new JsonRpcRequest("2.0", "2", "tools/call", params);
        try {
            return objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            throw new RuntimeException("Failed to serialize request", e);
        }
    }

    /**
     * Example: How to call the get_sqlite_schema tool
     */
    public String createGetSchemaRequest() {
        return createToolCallRequest("get_sqlite_schema", null);
    }

    /**
     * Example: How to call the query_sqlite tool
     */
    public String createQueryRequest(String sql) {
        Map<String, Object> arguments = Map.of("sql", sql);
        return createToolCallRequest("query_sqlite", arguments);
    }
}
