package me.devcoffee.mcp_demo.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Annotation to mark methods as AI-callable functions
 * This enables automatic function discovery and invocation via reflection
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AIFunction {
    /**
     * Function name (used for AI function calling)
     */
    String name();

    /**
     * Description of what this function does
     */
    String description();

    /**
     * Parameter definitions in format: "paramName:type:description"
     * Example: {"name:string:The user's name", "email:string:User's email address"}
     */
    String[] parameters() default {};

    /**
     * Whether this function requires human confirmation before execution
     * Set to false for read-only operations (get, find, list, etc.)
     * Set to true for CUD operations (create, update, delete)
     * Default: true (safe default)
     */
    boolean requiresConfirmation() default true;
}
