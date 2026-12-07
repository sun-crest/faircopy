package faircopy.identity;

/** 密码散列。实现放在进程适配层，领域模块不引用具体算法。 */
public interface PasswordHasher {

  String hash(String raw);

  boolean matches(String raw, String hash);
}
