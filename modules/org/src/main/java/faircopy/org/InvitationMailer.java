package faircopy.org;

/** 邀请信的发送接口。worker 在入队事务之外调用，测试可以换掉实现。 */
public interface InvitationMailer {

  void send(InvitationLetter letter);
}
