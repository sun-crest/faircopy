package faircopy.identity;

public final class Passwords {

  private Passwords() {}

  public static void require(String password) {
    if (password == null || password.length() < 8 || password.length() > 72) {
      throw DomainException.invalid("密码至少 8 位，最多 72 位");
    }
  }
}
