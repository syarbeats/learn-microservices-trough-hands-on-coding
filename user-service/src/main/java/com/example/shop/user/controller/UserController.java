package com.example.shop.user.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.shop.user.dto.UserRequest;
import com.example.shop.user.model.User;
import com.example.shop.user.service.UserService;
import com.example.shop.user.service.UserService.UnknownUserException;
import com.example.shop.user.service.UserService.UserConflictException;

@Tag(name = "Users")
@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "List all users, deactivated ones included")
    @GetMapping
    public List<User> all() {
        return userService.findAll();
    }

    @Operation(summary = "Get a user by id")
    @ApiResponse(responseCode = "200", description = "The user", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No user with this id", content = @Content)
    @GetMapping("/{id}")
    public ResponseEntity<User> one(@PathVariable Long id) {
        return ResponseEntity.of(userService.findById(id));
    }

    @Operation(summary = "Create a user", description = "New users are ACTIVE.")
    @ApiResponse(responseCode = "201", description = "The new user", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid email, or missing name or role", content = @Content)
    @ApiResponse(responseCode = "409", description = "The email belongs to another user", content = @Content)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    // owasp-ignore-next-line A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
    public User create(@Valid @RequestBody UserRequest request) {
        // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
        return userService.create(request);
    }

    @Operation(summary = "Change a user's email, name and role")
    @ApiResponse(responseCode = "200", description = "The changed user", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid email, or missing name or role", content = @Content)
    @ApiResponse(responseCode = "404", description = "No user with this id", content = @Content)
    @ApiResponse(responseCode = "409", description = "The email belongs to another user, or this is the only active admin",
            content = @Content)
    @PutMapping("/{id}")
    // owasp-ignore-next-line A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
    public User update(@PathVariable Long id, @Valid @RequestBody UserRequest request) {
        // owasp-ignore-next-line A01:2021-004, A09:2021-003 -- AdminAccessConfig lets only admins in and logs the change
        return userService.update(id, request);
    }

    @Operation(summary = "Activate a deactivated user")
    @ApiResponse(responseCode = "200", description = "The user, now ACTIVE", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No user with this id", content = @Content)
    @PostMapping("/{id}/activate")
    public User activate(@PathVariable Long id) {
        return userService.activate(id);
    }

    @Operation(summary = "Deactivate a user", description = "Users are not deleted, so that their history stays traceable.")
    @ApiResponse(responseCode = "200", description = "The user, now DEACTIVATED", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "No user with this id", content = @Content)
    @ApiResponse(responseCode = "409", description = "This is the only active admin", content = @Content)
    @PostMapping("/{id}/deactivate")
    public User deactivate(@PathVariable Long id) {
        return userService.deactivate(id);
    }

    @ExceptionHandler(UnknownUserException.class)
    public ResponseEntity<Map<String, String>> unknownUser(UnknownUserException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(UserConflictException.class)
    public ResponseEntity<Map<String, String>> conflict(UserConflictException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
    }
}
