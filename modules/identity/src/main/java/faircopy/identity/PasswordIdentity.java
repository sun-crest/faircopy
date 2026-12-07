package faircopy.identity;

import java.util.Optional;

public final class PasswordIdentity implements IdentityProvider {

  private final Users users;

  public PasswordIdentity(Users users) {
    this.users = users;
  }

  @Override
  public Optional<AuthenticatedUser> authenticate(String email, String password) {
    return users.verify(email, password);
  }
}
