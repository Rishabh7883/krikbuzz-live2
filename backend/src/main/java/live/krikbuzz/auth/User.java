package live.krikbuzz.auth;

import java.util.UUID;

public record User(UUID id, String email, String name, String role) {}
