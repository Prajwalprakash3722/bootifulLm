package me.devcoffee.mcp_demo.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import me.devcoffee.mcp_demo.dto.FunctionCall;
import me.devcoffee.mcp_demo.dto.ToolDefinition;
import me.devcoffee.mcp_demo.service.FunctionRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MCP (Model Context Protocol) Server
 * Provides standardized endpoints for AI clients to discover and invoke tools
 */
@RestController
@RequestMapping("/mcp")
@CrossOrigin(origins = "*") // Allow cross-origin for MCP clients
public class MCPController {

    @Lazy
    @Autowired
    private FunctionRegistry functionRegistry;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * MCP: List available tools
     * GET /mcp/tools
     */
    @GetMapping("/tools")
    public ResponseEntity<Map<String, Object>> listTools() {
        List<ToolDefinition> tools = functionRegistry.getAllToolDefinitions();

        Map<String, Object> response = new HashMap<>();
        response.put("tools", tools);
        response.put("count", tools.size());

        return ResponseEntity.ok(response);
    }

    /**
     * MCP: Get specific tool definition
     * GET /mcp/tools/{name}
     */
    @GetMapping("/tools/{name}")
    public ResponseEntity<Map<String, Object>> getTool(@PathVariable String name) {
        if (!functionRegistry.hasFunction(name)) {
            Map<String, Object> error = new HashMap<>();
            error.put("error", "Tool not found: " + name);
            return ResponseEntity.notFound().build();
        }

        FunctionRegistry.FunctionMetadata metadata = functionRegistry.getFunction(name);
        ToolDefinition tool = metadata.toToolDefinition();

        Map<String, Object> response = new HashMap<>();
        response.put("tool", tool);

        return ResponseEntity.ok(response);
    }

    /**
     * MCP: Invoke a tool
     * POST /mcp/invoke
     * Body: {"tool": "toolName", "arguments": {"param1": "value1", ...}}
     */
    @PostMapping("/invoke")
    public ResponseEntity<Map<String, Object>> invokeTool(@RequestBody Map<String, Object> request) {
        Map<String, Object> response = new HashMap<>();

        try {
            String toolName = (String) request.get("tool");
            @SuppressWarnings("unchecked")
            Map<String, String> arguments = (Map<String, String>) request.get("arguments");

            if (toolName == null || arguments == null) {
                response.put("error", "Missing 'tool' or 'arguments' in request");
                return ResponseEntity.badRequest().body(response);
            }

            // Invoke the function
            String result = functionRegistry.invokeFunction(toolName, arguments);

            response.put("success", true);
            response.put("tool", toolName);
            response.put("result", result);

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            response.put("success", false);
            response.put("error", e.getMessage());
            return ResponseEntity.status(500).body(response);
        }
    }

    /**
     * MCP: Server information
     * GET /mcp/info
     */
    @GetMapping("/info")
    public ResponseEntity<Map<String, Object>> getServerInfo() {
        Map<String, Object> info = new HashMap<>();
        info.put("name", "MCP Demo Server");
        info.put("version", "1.0.0");
        info.put("protocol", "MCP v1.0");
        info.put("description", "AI Function Calling server with Human-in-the-Loop confirmation");
        info.put("capabilities", Map.of(
            "tools", true,
            "human_confirmation", true,
            "persistence", true
        ));

        List<ToolDefinition> tools = functionRegistry.getAllToolDefinitions();
        info.put("available_tools", tools.size());

        return ResponseEntity.ok(info);
    }

    /**
     * MCP: Health check
     * GET /mcp/health
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> health = new HashMap<>();
        health.put("status", "healthy");
        health.put("timestamp", System.currentTimeMillis());

        return ResponseEntity.ok(health);
    }
}
