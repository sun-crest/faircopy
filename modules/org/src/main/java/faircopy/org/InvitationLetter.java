package faircopy.org;

import java.util.UUID;

public record InvitationLetter(
    UUID invitationId, String email, String organizationName, boolean accountExists) {}
