package com.hedley.mcp_start.service;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.tools.SqliteTools;

@Service
public class McpToolService {

    private final SqliteTools sqliteTools;
    private final ObjectMapper objectMapper;
    private final Map<String, Method> toolMethods;

    public McpToolService(SqliteTools sqliteTools, ObjectMapper objectMapper) {
        this.sqliteTools = sqliteTools;
        this.objectMapper = objectMapper;
        this.toolMethods = initializeToolMethods();
    }

    public Map<String, Object> listTools() {
        List<Map<String, Object>> tools = new ArrayList<>();

        Map<String, Object> schemaTool = new HashMap<>();
        schemaTool.put("name", "get_schema");
        schemaTool.put("description", "Return a concise schema of the database (non-internal tables only). Use this before writing queries.");
        schemaTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(),
            "required", List.of()
        ));
        tools.add(schemaTool);

        Map<String, Object> queryTool = new HashMap<>();
        queryTool.put("name", "query");
        queryTool.put("description", "Execute a safe, single-statement, read-only SELECT query against the database and return rows. Automatically applies LIMIT 1000 if not present.");
        queryTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "sql", Map.of(
                    "type", "string",
                    "description", "The SQL SELECT query to execute"
                )
            ),
            "required", List.of("sql")
        ));
        tools.add(queryTool);

        Map<String, Object> writeTool = new HashMap<>();
        writeTool.put("name", "write_data");
        writeTool.put("description", "Insert complete scrape data into the database. Input JSON format: {\"scrape\": {\"timestamp\": \"2025-01-01T12:00:00Z\", \"items\": [{\"price\": 356.99, \"name\": \"XFX RT 7600XT\", \"url\": \"https://example.com\", \"store\": \"Best Buy\", \"item_type\": \"GPU\"}]}}. Validates data against table schemas before insertion.");
        writeTool.put("inputSchema", Map.of(
            "type", "object",
            "properties", Map.of(
                "scrape", Map.of(
                    "type", "object",
                    "properties", Map.of(
                        "timestamp", Map.of("type", "string", "description", "ISO timestamp of the scrape"),
                        "items", Map.of(
                            "type", "array",
                            "items", Map.of(
                                "type", "object",
                                "properties", Map.of(
                                    "price", Map.of("type", "number", "description", "Item price"),
                                    "name", Map.of("type", "string", "description", "Item name"),
                                    "url", Map.of("type", "string", "description", "Item URL"),
                                    "store", Map.of("type", "string", "description", "Store name"),
                                    "item_type", Map.of("type", "string", "enum", List.of("CPU", "GPU"), "description", "Item type")
                                ),
                                "required", List.of("price", "name", "url", "store", "item_type")
                            )
                        )
                    ),
                    "required", List.of("timestamp", "items")
                )
            ),
            "required", List.of("scrape")
        ));
        tools.add(writeTool);

        return Map.of("tools", tools);
    }

    private Map<String, Method> initializeToolMethods() {
        Map<String, Method> methods = new HashMap<>();
        for (Method method : SqliteTools.class.getDeclaredMethods()) {
            Tool annotation = method.getAnnotation(Tool.class);
            if (annotation != null) {
                methods.put(annotation.name(), method);
            }
        }
        return methods;
    }
    
    public Object callTool(String toolName, Object arguments) throws Exception {
        Method method = toolMethods.get(toolName);
        if (method == null) {
            throw new IllegalArgumentException("Tool not found: " + toolName);
        }
        Object[] params = parseArguments(method, arguments);
        return method.invoke(sqliteTools, params);
    }

    public Object callToolFromParamsObject(Object paramsObject) throws Exception {
        if (!(paramsObject instanceof Map<?,?> params)) {
            throw new IllegalArgumentException("params must be an object");
        }
        Object toolName = params.get("name");
        Object arguments = params.get("arguments");
        if (toolName == null) {
            throw new IllegalArgumentException("params.name is required");
        }
        return callTool(String.valueOf(toolName), arguments);
    }

    private Object[] parseArguments(Method method, Object arguments) {
        if (arguments == null) {
            return new Object[0];
        }
        Class<?>[] paramTypes = method.getParameterTypes();
        if (paramTypes.length == 0) {
            return new Object[0];
        }
        if (paramTypes.length == 1 && !paramTypes[0].isPrimitive()) {
            return new Object[]{objectMapper.convertValue(arguments, paramTypes[0])};
        } else {
            @SuppressWarnings("unchecked")
            Map<String, Object> argsMap = (Map<String, Object>) arguments;
            Object[] params = new Object[paramTypes.length];
            for (int i = 0; i < paramTypes.length; i++) {
                Object value = argsMap.get("param" + i);
                params[i] = objectMapper.convertValue(value, paramTypes[i]);
            }
            return params;
        }
    }
}
