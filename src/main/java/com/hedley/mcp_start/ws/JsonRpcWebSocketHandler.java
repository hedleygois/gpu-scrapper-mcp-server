package com.hedley.mcp_start.ws;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.model.JsonRpcRequest;
import com.hedley.mcp_start.model.JsonRpcResponse;
import com.hedley.mcp_start.service.McpToolService;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
public class JsonRpcWebSocketHandler extends TextWebSocketHandler {

    private final ObjectMapper objectMapper;
    private final McpToolService mcpToolService;

    public JsonRpcWebSocketHandler(ObjectMapper objectMapper, McpToolService mcpToolService) {
        this.objectMapper = objectMapper;
        this.mcpToolService = mcpToolService;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonRpcRequest request = objectMapper.readValue(message.getPayload(), JsonRpcRequest.class);
            JsonRpcResponse response;
            switch (request.method()) {
                case "tools/list" -> response = JsonRpcResponse.success(request.id(), mcpToolService.listTools());
                case "tools/call" -> response = handleToolCall(request);
                default -> response = JsonRpcResponse.error(request.id(), -32601, "Method not found");
            }
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(response)));
        } catch (Exception e) {
            try {
                // Best-effort error response; id unknown if parse failed
                JsonRpcResponse response = JsonRpcResponse.error(null, -32700, "Parse/processing error: " + e.getMessage());
                session.sendMessage(new TextMessage(objectMapper.writeValueAsString(response)));
            } catch (Exception ignored) {
                // ignore secondary failures
            }
        }
    }

    private JsonRpcResponse handleToolCall(JsonRpcRequest request) {
        try {
            Object result = mcpToolService.callToolFromParamsObject(request.params());
            return JsonRpcResponse.success(request.id(), result);
        } catch (Exception e) {
            return JsonRpcResponse.error(request.id(), -32603, "Tool call failed: " + e.getMessage());
        }
    }
}
