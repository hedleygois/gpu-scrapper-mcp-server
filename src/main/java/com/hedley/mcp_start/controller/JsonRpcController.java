package com.hedley.mcp_start.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.model.JsonRpcRequest;
import com.hedley.mcp_start.model.JsonRpcResponse;
import com.hedley.mcp_start.service.McpToolService;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;

import java.util.List;
import java.util.Map;

@Controller
public class JsonRpcController {

    private final McpToolService mcpToolService;
    private final ObjectMapper objectMapper;

    public JsonRpcController(McpToolService mcpToolService, ObjectMapper objectMapper) {
        this.mcpToolService = mcpToolService;
        this.objectMapper = objectMapper;
    }

    @MessageMapping("/rpc")
    @SendTo("/topic/response")
    public JsonRpcResponse handleRpcRequest(JsonRpcRequest request) {
        try {
            switch (request.method()) {
                case "tools/list":
                    return JsonRpcResponse.success(request.id(), mcpToolService.listTools());
                case "tools/call":
                    return handleToolCall(request);
                default:
                    return JsonRpcResponse.error(request.id(), -32601, "Method not found");
            }
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Internal error: " + e.getMessage());
        }
    }

    private JsonRpcResponse handleToolCall(JsonRpcRequest request) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> params = (Map<String, Object>) request.params();
            String toolName = (String) params.get("name");
            Object arguments = params.get("arguments");
            
            Object result = mcpToolService.callTool(toolName, arguments);
            return JsonRpcResponse.success(request.id(), result);
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Tool call failed: " + e.getMessage());
        }
    }
}
