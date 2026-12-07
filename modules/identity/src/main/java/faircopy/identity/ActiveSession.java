package faircopy.identity;

import java.util.UUID;

public record ActiveSession(
    UUID sessionId,
    UserId userId,
    OrgId orgId,
    String email,
    String displayName,
    String organizationName,
    String orgRole) {}
