package faircopy.org;

import java.util.UUID;

public record InvitationResult(UUID id, String email, boolean joined) {}
