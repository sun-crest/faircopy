package faircopy.server;

import com.github.kagkarlsson.scheduler.Scheduler;
import faircopy.org.InvitationMail;
import faircopy.org.InvitationMailTasks;
import faircopy.org.InvitationWorkers;
import javax.sql.DataSource;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("worker")
@Component
class WorkerRuntime implements SmartLifecycle {

  private final DataSource dataSource;
  private final InvitationMail invitationMail;
  private Scheduler scheduler;

  WorkerRuntime(DataSource dataSource, InvitationMail invitationMail) {
    this.dataSource = dataSource;
    this.invitationMail = invitationMail;
  }

  @Override
  public void start() {
    SchemaReadiness.requireCurrent(dataSource);
    scheduler = InvitationWorkers.create(dataSource, InvitationMailTasks.task(invitationMail));
    scheduler.start();
  }

  @Override
  public void stop() {
    if (scheduler != null) {
      scheduler.stop();
    }
  }

  @Override
  public boolean isRunning() {
    return scheduler != null;
  }
}
