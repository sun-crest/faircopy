package faircopy.org;

import java.util.UUID;

public record MemberSummary(
    UUID userId, String email, String displayName, String orgRole, String projectRole) {}
