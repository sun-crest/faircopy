package faircopy.org;

import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.task.Task;
import java.time.Duration;
import javax.sql.DataSource;

/** worker 消费 scheduled_tasks 的方式。入队发生在领域事务里，这里只负责拉起调度。 */
public final class InvitationWorkers {

  public static final String TABLE = "scheduled_tasks";

  private InvitationWorkers() {}

  public static Scheduler create(DataSource dataSource, Task<?>... tasks) {
    return Scheduler.create(dataSource, tasks)
        .tableName(TABLE)
        .serializer(new InvitationIdSerializer())
        .enablePriority()
        .pollingInterval(Duration.ofMillis(200))
        .shutdownMaxWait(Duration.ofSeconds(5))
        .build();
  }
}
