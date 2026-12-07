package faircopy.server;

import com.github.kagkarlsson.scheduler.Scheduler;
import com.github.kagkarlsson.scheduler.task.Task;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Profile("worker")
@Component
class WorkerRuntime implements SmartLifecycle {

  private final DataSource dataSource;
  private Scheduler scheduler;

  WorkerRuntime(DataSource dataSource) {
    this.dataSource = dataSource;
  }

  @Override
  public void start() {
    SchemaReadiness.requireCurrent(dataSource);
    List<Task<?>> tasks = List.of();
    scheduler =
        Scheduler.create(dataSource, tasks).tableName("scheduled_tasks").enablePriority().build();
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
