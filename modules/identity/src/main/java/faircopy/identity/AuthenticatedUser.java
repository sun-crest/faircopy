package faircopy.identity;

public record AuthenticatedUser(UserId id, String email, String displayName) {}
