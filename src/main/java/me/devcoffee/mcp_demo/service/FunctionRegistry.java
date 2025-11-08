package me.devcoffee.mcp_demo.service;

import me.devcoffee.mcp_demo.annotation.AIFunction;
import me.devcoffee.mcp_demo.dto.ToolDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Registry for AI-callable functions
 * Automatically discovers methods annotated with @AIFunction and provides dynamic invocation
 * Uses lazy bean initialization to avoid circular dependencies
 */
@Component
public class FunctionRegistry {

    private final ApplicationContext applicationContext;
    private final Map<String, FunctionMetadata> functions = new HashMap<>();

    public FunctionRegistry(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    @PostConstruct
    public void init() {
        scanForFunctions();
    }

    /**
     * Scan all Spring bean definitions for @AIFunction annotated methods
     * This scans the class definitions, not the actual bean instances (lazy)
     */
    private void scanForFunctions() {
        ConfigurableListableBeanFactory beanFactory =
            ((ConfigurableApplicationContext) applicationContext).getBeanFactory();

        String[] beanNames = applicationContext.getBeanDefinitionNames();

        for (String beanName : beanNames) {
            try {
                // Get bean definition instead of actual bean to avoid circular dependencies
                BeanDefinition beanDef = beanFactory.getBeanDefinition(beanName);
                String className = beanDef.getBeanClassName();

                if (className == null) {
                    continue;
                }

                // Load the class
                Class<?> beanClass = Class.forName(className);

                // Scan methods in this class
                for (Method method : beanClass.getDeclaredMethods()) {
                    if (method.isAnnotationPresent(AIFunction.class)) {
                        AIFunction annotation = method.getAnnotation(AIFunction.class);

                        // Store metadata with bean name (not the actual bean instance)
                        FunctionMetadata metadata = new FunctionMetadata(
                            beanName,
                            method,
                            annotation.name(),
                            annotation.description(),
                            annotation.parameters(),
                            annotation.requiresConfirmation()
                        );

                        functions.put(annotation.name(), metadata);
                        System.out.println("Registered AI function: " + annotation.name());
                    }
                }
            } catch (ClassNotFoundException e) {
                // Skip beans we can't load
            } catch (Exception e) {
                // Skip beans that cause errors during scanning
                System.err.println("Error scanning bean " + beanName + ": " + e.getMessage());
            }
        }
    }

    /**
     * Get all available tool definitions for the AI
     */
    public List<ToolDefinition> getAllToolDefinitions() {
        List<ToolDefinition> tools = new ArrayList<>();

        for (FunctionMetadata metadata : functions.values()) {
            tools.add(metadata.toToolDefinition());
        }

        return tools;
    }

    /**
     * Invoke a function by name with given arguments
     * Bean is retrieved lazily only when invoking
     */
    public String invokeFunction(String functionName, Map<String, String> arguments) {
        FunctionMetadata metadata = functions.get(functionName);

        if (metadata == null) {
            throw new IllegalArgumentException("Unknown function: " + functionName);
        }

        try {
            // Get the actual bean instance NOW (lazily)
            Object bean = applicationContext.getBean(metadata.getBeanName());
            return metadata.invoke(bean, arguments);
        } catch (Exception e) {
            System.err.println("Error invoking function " + functionName + ": " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Function invocation failed: " + e.getMessage(), e);
        }
    }

    /**
     * Check if a function exists
     */
    public boolean hasFunction(String functionName) {
        return functions.containsKey(functionName);
    }

    /**
     * Get function metadata
     */
    public FunctionMetadata getFunction(String functionName) {
        return functions.get(functionName);
    }

    /**
     * Metadata for a registered function
     * Stores bean name instead of bean instance to avoid circular dependencies
     */
    public static class FunctionMetadata {
        private final String beanName;  // Changed from Object bean
        private final Method method;
        private final String name;
        private final String description;
        private final String[] parameterDefs;
        private final boolean requiresConfirmation;

        public FunctionMetadata(String beanName, Method method, String name, String description, String[] parameterDefs, boolean requiresConfirmation) {
            this.beanName = beanName;
            this.method = method;
            this.name = name;
            this.description = description;
            this.parameterDefs = parameterDefs;
            this.requiresConfirmation = requiresConfirmation;
        }

        public String getBeanName() {
            return beanName;
        }

        public boolean requiresConfirmation() {
            return requiresConfirmation;
        }

        public String invoke(Object bean, Map<String, String> arguments) throws Exception {
            // Get method parameters
            Class<?>[] paramTypes = method.getParameterTypes();
            Object[] args = new Object[paramTypes.length];

            // Extract parameter names from the annotation
            String[] paramNames = new String[parameterDefs.length];
            for (int i = 0; i < parameterDefs.length; i++) {
                String[] parts = parameterDefs[i].split(":");
                paramNames[i] = parts[0];
            }

            // Map arguments to method parameters
            for (int i = 0; i < paramNames.length; i++) {
                String argValue = arguments.get(paramNames[i]);
                args[i] = convertArgument(argValue, paramTypes[i]);
            }

            // Invoke the method
            Object result = method.invoke(bean, args);

            return result != null ? result.toString() : "Operation completed successfully";
        }

        private Object convertArgument(String value, Class<?> targetType) {
            if (value == null) {
                return null;
            }

            if (targetType == String.class) {
                return value;
            } else if (targetType == Long.class || targetType == long.class) {
                return Long.parseLong(value);
            } else if (targetType == Integer.class || targetType == int.class) {
                return Integer.parseInt(value);
            } else if (targetType == Boolean.class || targetType == boolean.class) {
                return Boolean.parseBoolean(value);
            }

            return value;
        }

        public ToolDefinition toToolDefinition() {
            Map<String, Object> parameters = new HashMap<>();

            for (String paramDef : parameterDefs) {
                String[] parts = paramDef.split(":", 3);
                if (parts.length >= 3) {
                    String paramName = parts[0];
                    String paramType = parts[1];
                    String paramDesc = parts[2];

                    Map<String, String> paramDetails = new HashMap<>();
                    paramDetails.put("type", paramType);
                    paramDetails.put("description", paramDesc);

                    parameters.put(paramName, paramDetails);
                }
            }

            return new ToolDefinition(name, description, parameters);
        }

        public String getName() {
            return name;
        }

        public String getDescription() {
            return description;
        }
    }
}
