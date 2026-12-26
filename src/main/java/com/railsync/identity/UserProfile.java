package com.railsync.identity;

import java.util.UUID;

public record UserProfile(UUID id, String email, String fullName, String role) {
}
