package me.devcoffee.mcp_demo.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Represents a message in the conversation history for multi-step execution
 * Tracks user messages, assistant function calls, and function results
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ConversationMessage {

    /**
     * Role of the message sender
     * - "user": User's input message
     * - "assistant": LLM's response (may include function call)
     * - "function": Result from function execution
     */
    private String role;

    /**
     * Text content of the message
     */
    private String content;

    /**
     * Function call details (only present for assistant role with function calls)
     */
    private FunctionCall functionCall;

    /**
     * Function name (only present for function role)
     */
    private String functionName;

    /**
     * Create a user message
     */
    public static ConversationMessage userMessage(String content) {
        return new ConversationMessage("user", content, null, null);
    }

    /**
     * Create an assistant message with function call
     */
    public static ConversationMessage assistantFunctionCall(FunctionCall functionCall) {
        return new ConversationMessage("assistant", null, functionCall, null);
    }

    /**
     * Create an assistant text message (no function call)
     */
    public static ConversationMessage assistantMessage(String content) {
        return new ConversationMessage("assistant", content, null, null);
    }

    /**
     * Create a function result message
     */
    public static ConversationMessage functionResult(String functionName, String result) {
        return new ConversationMessage("function", result, null, functionName);
    }
}
