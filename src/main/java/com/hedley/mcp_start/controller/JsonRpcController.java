package com.hedley.mcp_start.controller;

import java.util.Map;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.model.JsonRpcRequest;
import com.hedley.mcp_start.model.JsonRpcResponse;
import com.hedley.mcp_start.service.McpToolService;

// Keepig this one just for STOMP testing
@Controller
public class JsonRpcController {

    private final McpToolService mcpService;
    private final ObjectMapper objectMapper;
    private boolean initialized = false;

    public JsonRpcController(McpToolService mcpServerService, ObjectMapper objectMapper) {
        this.mcpService = mcpServerService;
        this.objectMapper = objectMapper;
    }

    @MessageMapping("/rpc")
    @SendTo("/topic/response")
    public JsonRpcResponse handleRpcRequest(JsonRpcRequest request) {
        try {
            if (!initialized && !"initialize".equals(request.method())) {
                return JsonRpcResponse.error(request.id(), -32002,
                        "Server not initialized. Call initialize method first.");
            }

            switch (request.method()) {
                case "initialize":
                    return handleInitialize(request);
                case "tools/list":
                    return JsonRpcResponse.success(request.id(), mcpService.listTools());
                case "tools/call":
                    return handleToolCall(request);
                default:
                    return JsonRpcResponse.error(request.id(), -32601, "Method not found");
            }
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Internal error: " + e.getMessage());
        }
    }

    private JsonRpcResponse handleInitialize(JsonRpcRequest request) {
        try {
            Map<String, Object> params = (Map<String, Object>) request.params();

            if (params == null || !params.containsKey("protocolVersion") || !params.containsKey("capabilities")) {
                return JsonRpcResponse.error(request.id(), -32602,
                        "Invalid params: protocolVersion and capabilities required");
            }

            initialized = true;

            Map<String, Object> result = Map.of(
                    "protocolVersion", "2025-03-26",
                    "capabilities", Map.of(
                            "tools", Map.of("listChanged", false)),
                    "serverInfo", Map.of(
                            "name", "sqlite-mcp-server",
                            "version", "1.0.0"));

            return JsonRpcResponse.success(request.id(), result);
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Initialization failed: " + e.getMessage());
        }
    }

    private JsonRpcResponse handleToolCall(JsonRpcRequest request) {
        try {
            Map<String, Object> params = (Map<String, Object>) request.params();

            if (params == null || !params.containsKey("name")) {
                return JsonRpcResponse.error(request.id(), -32602,
                        "Invalid params: name is required");
            }

            String toolName = (String) params.get("name");

            Object result = mcpService.callTool(toolName, request.params());

            // Wrap result in MCP tool call result format
            Map<String, Object> toolResult = Map.of(
                    "content", java.util.List.of(
                            Map.of(
                                    "type", "text",
                                    "text", objectMapper.writeValueAsString(result))),
                    "isError", false);

            return JsonRpcResponse.success(request.id(), toolResult);
        } catch (IllegalArgumentException e) {
            Map<String, Object> errorResult = Map.of(
                    "content", java.util.List.of(
                            Map.of(
                                    "type", "text",
                                    "text", "Error: " + e.getMessage())),
                    "isError", true);
            return JsonRpcResponse.success(request.id(), errorResult);
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Tool call failed: " + e.getMessage());
        }
    }
}