package com.hedley.mcp_start.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hedley.mcp_start.tools.SqliteTools;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Service;

import java.lang.reflect.Method;
import java.util.*;
import java.util.stream.Collectors;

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

    public List<Map<String, Object>> listTools() {
        return toolMethods.entrySet().stream()
                .map(entry -> {
                    Method method = entry.getValue();
                    Tool annotation = method.getAnnotation(Tool.class);
                    Map<String, Object> tool = new HashMap<>();
                    tool.put("name", annotation.name());
                    tool.put("description", annotation.description());
                    tool.put("inputSchema", createInputSchema(method));
                    return tool;
                })
                .collect(Collectors.toList());
    }

    public Object callTool(String toolName, Object arguments) throws Exception {
        Method method = toolMethods.get(toolName);
        if (method == null) {
            throw new IllegalArgumentException("Tool not found: " + toolName);
        }
        Object[] params = parseArguments(method, arguments);
        return method.invoke(sqliteTools, params);
    }

    // Convenience for raw WS handler where params = { name, arguments }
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

    private Map<String, Object> createInputSchema(Method method) {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        Map<String, Object> properties = new HashMap<>();
        Class<?>[] paramTypes = method.getParameterTypes();
        if (paramTypes.length == 1 && !paramTypes[0].isPrimitive()) {
            properties.put("input", Map.of("type", "object"));
        } else {
            for (int i = 0; i < paramTypes.length; i++) {
                properties.put("param" + i, Map.of("type", getJsonType(paramTypes[i])));
            }
        }
        schema.put("properties", properties);
        return schema;
    }

    private String getJsonType(Class<?> type) {
        if (type == String.class) return "string";
        if (type == Integer.class || type == int.class) return "integer";
        if (type == Long.class || type == long.class) return "integer";
        if (type == Double.class || type == double.class) return "number";
        if (type == Boolean.class || type == boolean.class) return "boolean";
        return "object";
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
