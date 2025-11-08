package me.devcoffee.mcp_demo.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import me.devcoffee.mcp_demo.service.FunctionRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/**
 * MCP JSON-RPC 2.0 Server
 * Implements the Model Context Protocol for Claude Desktop integration
 */
@RestController
@RequestMapping("/mcp-jsonrpc")
public class McpJsonRpcController {

    @Lazy
    @Autowired
    private FunctionRegistry functionRegistry;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Main MCP endpoint that accepts JSON-RPC 2.0 requests via stdin
     * This is called by Claude Desktop MCP client using curl
     */
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> handleJsonRpcRequest(@RequestBody String requestBody) {
        System.out.println("\n=== MCP JSON-RPC Request ===");
        System.out.println("Request: " + requestBody);

        try {
            JsonNode request = objectMapper.readTree(requestBody);

            String method = request.has("method") ? request.get("method").asText() : null;
            JsonNode params = request.get("params");
            Object id = request.has("id") ? extractId(request.get("id")) : null;

            System.out.println("Method: " + method);
            System.out.println("ID: " + id);

            // Handle different MCP methods
            if ("initialize".equals(method)) {
                return handleInitialize(id, params);
            } else if ("tools/list".equals(method)) {
                return handleToolsList(id);
            } else if ("tools/call".equals(method)) {
                return handleToolsCall(id, params);
            } else if ("notifications/cancelled".equals(method)) {
                // Client cancelled a request - no response needed
                return null;
            } else {
                return createErrorResponse(id, -32601, "Method not found: " + method);
            }

        } catch (Exception e) {
            System.err.println("Error processing JSON-RPC request: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse(null, -32700, "Parse error: " + e.getMessage());
        }
    }

    /**
     * Handle initialize request
     */
    private Map<String, Object> handleInitialize(Object id, JsonNode params) {
        System.out.println("Handling initialize request");

        Map<String, Object> result = new HashMap<>();
        result.put("protocolVersion", "2025-06-18");

        Map<String, Object> capabilities = new HashMap<>();

        Map<String, Object> tools = new HashMap<>();
        tools.put("listChanged", false);
        capabilities.put("tools", tools);

        result.put("capabilities", capabilities);

        Map<String, Object> serverInfo = new HashMap<>();
        serverInfo.put("name", "library-system");
        serverInfo.put("version", "1.0.0");
        result.put("serverInfo", serverInfo);

        return createSuccessResponse(id, result);
    }

    /**
     * Handle tools/list request
     */
    private Map<String, Object> handleToolsList(Object id) {
        System.out.println("Handling tools/list request");

        Map<String, Object> result = new HashMap<>();
        ArrayNode toolsArray = objectMapper.createArrayNode();

        // Get all registered functions
        for (var toolDef : functionRegistry.getAllToolDefinitions()) {
            ObjectNode tool = objectMapper.createObjectNode();
            tool.put("name", toolDef.getName());
            tool.put("description", toolDef.getDescription());

            // Build input schema
            ObjectNode inputSchema = tool.putObject("inputSchema");
            inputSchema.put("type", "object");

            ObjectNode properties = inputSchema.putObject("properties");
            for (Map.Entry<String, Object> param : toolDef.getParameters().entrySet()) {
                ObjectNode prop = properties.putObject(param.getKey());
                @SuppressWarnings("unchecked")
                Map<String, String> paramDetails = (Map<String, String>) param.getValue();
                prop.put("type", paramDetails.get("type"));
                prop.put("description", paramDetails.get("description"));
            }

            ArrayNode required = inputSchema.putArray("required");
            toolDef.getParameters().keySet().forEach(required::add);

            toolsArray.add(tool);
        }

        try {
            result.put("tools", objectMapper.readValue(toolsArray.toString(), Object.class));
        } catch (Exception e) {
            System.err.println("Error converting tools array: " + e.getMessage());
        }

        return createSuccessResponse(id, result);
    }

    /**
     * Handle tools/call request
     */
    private Map<String, Object> handleToolsCall(Object id, JsonNode params) {
        System.out.println("Handling tools/call request");

        try {
            String toolName = params.get("name").asText();
            JsonNode argumentsNode = params.get("arguments");

            System.out.println("Tool: " + toolName);
            System.out.println("Arguments: " + argumentsNode);

            // Convert arguments to Map<String, String>
            Map<String, String> arguments = new HashMap<>();
            argumentsNode.fields().forEachRemaining(entry -> {
                arguments.put(entry.getKey(), entry.getValue().asText());
            });

            // Check if function exists
            if (!functionRegistry.hasFunction(toolName)) {
                return createErrorResponse(id, -32602, "Unknown tool: " + toolName);
            }

            // Execute the function
            String result = functionRegistry.invokeFunction(toolName, arguments);

            // Build response
            Map<String, Object> resultMap = new HashMap<>();
            ArrayNode contentArray = objectMapper.createArrayNode();
            ObjectNode textContent = contentArray.addObject();
            textContent.put("type", "text");
            textContent.put("text", result);

            try {
                resultMap.put("content", objectMapper.readValue(contentArray.toString(), Object.class));
            } catch (Exception e) {
                System.err.println("Error converting content array: " + e.getMessage());
            }

            return createSuccessResponse(id, resultMap);

        } catch (Exception e) {
            System.err.println("Error executing tool: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse(id, -32603, "Tool execution failed: " + e.getMessage());
        }
    }

    /**
     * Create JSON-RPC 2.0 success response
     */
    private Map<String, Object> createSuccessResponse(Object id, Map<String, Object> result) {
        Map<String, Object> response = new HashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);
        response.put("result", result);

        System.out.println("Success response: " + response);
        return response;
    }

    /**
     * Create JSON-RPC 2.0 error response
     */
    private Map<String, Object> createErrorResponse(Object id, int code, String message) {
        Map<String, Object> response = new HashMap<>();
        response.put("jsonrpc", "2.0");
        response.put("id", id);

        Map<String, Object> error = new HashMap<>();
        error.put("code", code);
        error.put("message", message);
        response.put("error", error);

        System.err.println("Error response: " + response);
        return response;
    }

    /**
     * Extract ID from JSON node (can be string, number, or null)
     */
    private Object extractId(JsonNode idNode) {
        if (idNode.isNumber()) {
            return idNode.asLong();
        } else if (idNode.isTextual()) {
            return idNode.asText();
        } else {
            return null;
        }
    }
}
