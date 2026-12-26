package com.emptypaper.auth;

import com.emptypaper.user.AppUser;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 100) String displayName,
        @NotBlank @Size(min = 8, max = 72) String password
    ) {}

    public record LoginRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 72) String password
    ) {}

    public record UserResponse(Long id, String email, String displayName, String role) {
        public static UserResponse from(AppUser user) {
            return new UserResponse(user.getId(), user.getEmail(),
                    user.getDisplayName(), user.getRole().name());
        }
    }

    public record LoginResponse(String token, String tokenType, long expiresIn, UserResponse user) {}
}
