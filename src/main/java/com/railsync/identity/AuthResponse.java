package com.railsync.identity;

public record AuthResponse(String tokenType, String accessToken, long expiresInSeconds, UserProfile profile) {
}
