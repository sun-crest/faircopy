package faircopy.identity;

import java.util.Optional;

/** 登录方式。第一期是邮箱加密码，以后可以换实现，会话表不变。 */
public interface IdentityProvider {

  Optional<AuthenticatedUser> authenticate(String email, String password);
}
