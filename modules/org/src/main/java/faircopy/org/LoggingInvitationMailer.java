package faircopy.org;

/** 第一期不把邀请信发到外网。worker 仍然会消费任务并调用这个实现。 */
public final class LoggingInvitationMailer implements InvitationMailer {

  private static final System.Logger LOG =
      System.getLogger(LoggingInvitationMailer.class.getName());

  @Override
  public void send(InvitationLetter letter) {
    LOG.log(
        System.Logger.Level.INFO,
        "invitation {0} for {1} in {2}",
        letter.invitationId(),
        letter.email(),
        letter.organizationName());
  }
}
