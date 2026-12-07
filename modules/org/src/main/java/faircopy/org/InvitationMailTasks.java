package faircopy.org;

import com.github.kagkarlsson.scheduler.task.helper.OneTimeTask;
import com.github.kagkarlsson.scheduler.task.helper.Tasks;
import java.util.UUID;

public final class InvitationMailTasks {

  public static final String NAME = "invitation-mail";

  private InvitationMailTasks() {}

  public static OneTimeTask<UUID> task(InvitationMail mail) {
    return Tasks.oneTime(NAME, UUID.class)
        .execute((instance, context) -> mail.deliver(instance.getData()));
  }
}
