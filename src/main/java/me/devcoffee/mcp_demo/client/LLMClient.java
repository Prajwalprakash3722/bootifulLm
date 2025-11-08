package me.devcoffee.mcp_demo.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import me.devcoffee.mcp_demo.dto.ConversationMessage;
import me.devcoffee.mcp_demo.dto.FunctionCall;
import me.devcoffee.mcp_demo.dto.LLMResponse;
import me.devcoffee.mcp_demo.dto.ToolDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.*;

/**
 * OpenAI LLM Client using REST API directly
 * Calls OpenAI's Chat Completion API with function calling support
 */
@Component
public class LLMClient {

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.model}")
    private String model;

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    public LLMClient(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder
            .baseUrl("https://api.openai.com/v1")
            .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
            .build();
        this.objectMapper = objectMapper;
    }

    /**
     * Processes a user prompt using OpenAI's function calling feature
     */
    public LLMResponse processPrompt(String prompt, List<ToolDefinition> tools) {
        System.out.println("LLMClient: Processing prompt with OpenAI - " + prompt);

        try {
            // Build the request payload
            ObjectNode request = objectMapper.createObjectNode();
            request.put("model", model);
            request.put("temperature", 0.7);

            // Add messages
            ArrayNode messages = request.putArray("messages");
            ObjectNode systemMessage = messages.addObject();
            systemMessage.put("role", "system");
            systemMessage.put("content",
                "You are a helpful assistant that can manage users and books. " +
                "Use the provided functions to help users accomplish their tasks.");

            ObjectNode userMessage = messages.addObject();
            userMessage.put("role", "user");
            userMessage.put("content", prompt);

            // Add functions
            ArrayNode functions = request.putArray("functions");
            for (ToolDefinition tool : tools) {
                ObjectNode function = functions.addObject();
                function.put("name", tool.getName());
                function.put("description", tool.getDescription());

                // Build parameters schema
                ObjectNode parameters = function.putObject("parameters");
                parameters.put("type", "object");

                ObjectNode properties = parameters.putObject("properties");
                for (Map.Entry<String, Object> param : tool.getParameters().entrySet()) {
                    ObjectNode prop = properties.putObject(param.getKey());
                    @SuppressWarnings("unchecked")
                    Map<String, String> paramDetails = (Map<String, String>) param.getValue();
                    prop.put("type", paramDetails.get("type"));
                    prop.put("description", paramDetails.get("description"));
                }

                ArrayNode required = parameters.putArray("required");
                tool.getParameters().keySet().forEach(required::add);

                System.out.println("Registered function: " + tool.getName());
            }

            // Make the API call
            String response = webClient.post()
                .uri("/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .block();

            // Parse the response
            return parseOpenAIResponse(response);

        } catch (Exception e) {
            System.err.println("Error calling OpenAI API: " + e.getMessage());
            e.printStackTrace();

            return new LLMResponse(
                "Error communicating with AI service: " + e.getMessage(),
                null
            );
        }
    }

    /**
     * Processes a prompt with conversation history for multi-step execution
     * Includes previous messages, function calls, and results
     */
    public LLMResponse processPromptWithHistory(
        String prompt,
        List<ToolDefinition> tools,
        List<ConversationMessage> history
    ) {
        System.out.println("LLMClient: Processing prompt with history - " + prompt);
        System.out.println("History size: " + (history != null ? history.size() : 0));

        try {
            // Build the request payload
            ObjectNode request = objectMapper.createObjectNode();
            request.put("model", model);
            request.put("temperature", 0.7);

            // Add messages (including history)
            ArrayNode messages = request.putArray("messages");

            // System message
            ObjectNode systemMessage = messages.addObject();
            systemMessage.put("role", "system");
            systemMessage.put("content",
                "You are a helpful assistant that can manage users and books. " +
                "Use the provided functions to help users accomplish their tasks. " +
                "When a multi-step task is requested, execute one function at a time. " +
                "After each function execution, determine if more steps are needed. " +
                "If the task is complete, respond with a summary message without calling any function.");

            // Add conversation history
            if (history != null && !history.isEmpty()) {
                for (ConversationMessage msg : history) {
                    ObjectNode historyMessage = messages.addObject();
                    historyMessage.put("role", msg.getRole());

                    if ("user".equals(msg.getRole())) {
                        historyMessage.put("content", msg.getContent());
                    } else if ("assistant".equals(msg.getRole())) {
                        if (msg.getFunctionCall() != null) {
                            // Assistant message with function call
                            historyMessage.putNull("content");
                            ObjectNode functionCallNode = historyMessage.putObject("function_call");
                            functionCallNode.put("name", msg.getFunctionCall().getName());

                            // Convert arguments map to JSON string
                            String argsJson = objectMapper.writeValueAsString(msg.getFunctionCall().getArguments());
                            functionCallNode.put("arguments", argsJson);
                        } else {
                            // Assistant text message
                            historyMessage.put("content", msg.getContent());
                        }
                    } else if ("function".equals(msg.getRole())) {
                        // Function result message
                        historyMessage.put("name", msg.getFunctionName());
                        historyMessage.put("content", msg.getContent());
                    }

                    System.out.println("Added history: " + msg.getRole() +
                        (msg.getFunctionCall() != null ? " [function: " + msg.getFunctionCall().getName() + "]" : ""));
                }
            }

            // Add current user prompt (if not already in history)
            if (prompt != null && !prompt.isEmpty()) {
                ObjectNode userMessage = messages.addObject();
                userMessage.put("role", "user");
                userMessage.put("content", prompt);
            }

            // Add functions
            ArrayNode functions = request.putArray("functions");
            for (ToolDefinition tool : tools) {
                ObjectNode function = functions.addObject();
                function.put("name", tool.getName());
                function.put("description", tool.getDescription());

                // Build parameters schema
                ObjectNode parameters = function.putObject("parameters");
                parameters.put("type", "object");

                ObjectNode properties = parameters.putObject("properties");
                for (Map.Entry<String, Object> param : tool.getParameters().entrySet()) {
                    ObjectNode prop = properties.putObject(param.getKey());
                    @SuppressWarnings("unchecked")
                    Map<String, String> paramDetails = (Map<String, String>) param.getValue();
                    prop.put("type", paramDetails.get("type"));
                    prop.put("description", paramDetails.get("description"));
                }

                ArrayNode required = parameters.putArray("required");
                tool.getParameters().keySet().forEach(required::add);
            }

            // Make the API call
            String response = webClient.post()
                .uri("/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(String.class)
                .block();

            // Parse the response
            return parseOpenAIResponse(response);

        } catch (Exception e) {
            System.err.println("Error calling OpenAI API with history: " + e.getMessage());
            e.printStackTrace();

            return new LLMResponse(
                "Error communicating with AI service: " + e.getMessage(),
                null
            );
        }
    }

    /**
     * Parse OpenAI's response to extract function call or text response
     */
    private LLMResponse parseOpenAIResponse(String responseJson) {
        try {
            JsonNode root = objectMapper.readTree(responseJson);
            JsonNode choices = root.get("choices");

            if (choices == null || choices.isEmpty()) {
                return new LLMResponse("No response from AI", null);
            }

            JsonNode message = choices.get(0).get("message");

            // Check if there's a function call
            JsonNode functionCallNode = message.get("function_call");
            if (functionCallNode != null) {
                String functionName = functionCallNode.get("name").asText();
                String argumentsJson = functionCallNode.get("arguments").asText();

                System.out.println("OpenAI suggested function: " + functionName);
                System.out.println("Arguments JSON: " + argumentsJson);

                // Parse arguments
                Map<String, String> arguments = parseArgumentsJson(argumentsJson);

                FunctionCall functionCall = new FunctionCall(functionName, arguments);
                return new LLMResponse(null, functionCall);
            } else {
                // No function call - return text response
                String content = message.get("content").asText();
                System.out.println("OpenAI text response: " + content);
                return new LLMResponse(content, null);
            }

        } catch (Exception e) {
            System.err.println("Error parsing OpenAI response: " + e.getMessage());
            return new LLMResponse("Error parsing AI response", null);
        }
    }

    /**
     * Parse the JSON arguments string into a Map
     */
    private Map<String, String> parseArgumentsJson(String argumentsJson) {
        try {
            JsonNode jsonNode = objectMapper.readTree(argumentsJson);
            Map<String, String> arguments = new HashMap<>();

            jsonNode.fields().forEachRemaining(entry -> {
                String key = entry.getKey();
                String value = entry.getValue().asText();
                arguments.put(key, value);
                System.out.println("  Parsed argument: " + key + " = " + value);
            });

            return arguments;

        } catch (Exception e) {
            System.err.println("Error parsing function arguments: " + e.getMessage());
            return new HashMap<>();
        }
    }
}
