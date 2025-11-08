package me.devcoffee.mcp_demo.service;

import me.devcoffee.mcp_demo.annotation.AIFunction;
import me.devcoffee.mcp_demo.model.User;
import me.devcoffee.mcp_demo.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    @Autowired
    private UserRepository userRepository;

    @AIFunction(
        name = "createUser",
        description = "Creates a new user with the specified name and email address",
        parameters = {
            "name:string:The user's full name",
            "email:string:The user's email address"
        }
    )
    public String createUser(String name, String email) {
        if (userRepository.existsByEmail(email)) {
            return "Error: User with email " + email + " already exists";
        }

        User user = new User();
        user.setName(name);
        user.setEmail(email);

        User saved = userRepository.save(user);
        System.out.println("UserService: Created user - " + saved);

        return String.format("Successfully created user: %s (ID: %d, Email: %s)",
            saved.getName(), saved.getId(), saved.getEmail());
    }

    @AIFunction(
        name = "getUserById",
        description = "Retrieves a user by their ID",
        parameters = {
            "id:string:The user's ID"
        },
        requiresConfirmation = false
    )
    public String getUserById(String id) {
        Long userId = Long.parseLong(id);
        Optional<User> user = userRepository.findById(userId);

        if (user.isPresent()) {
            User u = user.get();
            return String.format("User found: %s (ID: %d, Email: %s)",
                u.getName(), u.getId(), u.getEmail());
        } else {
            return "User not found with ID: " + id;
        }
    }

    @AIFunction(
        name = "getAllUsers",
        description = "Retrieves all users in the system",
        parameters = {},
        requiresConfirmation = false
    )
    public String getAllUsers() {
        List<User> users = userRepository.findAll();

        if (users.isEmpty()) {
            return "No users found in the system";
        }

        StringBuilder result = new StringBuilder();
        result.append(String.format("Found %d user(s):\n", users.size()));
        for (User user : users) {
            result.append(String.format("- %s (ID: %d, Email: %s)\n",
                user.getName(), user.getId(), user.getEmail()));
        }

        return result.toString();
    }

    @AIFunction(
        name = "updateUser",
        description = "Updates an existing user's information",
        parameters = {
            "id:string:The user's ID",
            "name:string:The user's new name",
            "email:string:The user's new email address"
        }
    )
    public String updateUser(String id, String name, String email) {
        Long userId = Long.parseLong(id);
        Optional<User> userOpt = userRepository.findById(userId);

        if (!userOpt.isPresent()) {
            return "Error: User not found with ID: " + id;
        }

        User user = userOpt.get();
        user.setName(name);
        user.setEmail(email);

        User updated = userRepository.save(user);
        return String.format("Successfully updated user: %s (ID: %d, Email: %s)",
            updated.getName(), updated.getId(), updated.getEmail());
    }

    @AIFunction(
        name = "deleteUser",
        description = "Deletes a user by their ID",
        parameters = {
            "id:string:The user's ID to delete"
        }
    )
    public String deleteUser(String id) {
        Long userId = Long.parseLong(id);

        if (!userRepository.existsById(userId)) {
            return "Error: User not found with ID: " + id;
        }

        userRepository.deleteById(userId);
        return "Successfully deleted user with ID: " + id;
    }
}
