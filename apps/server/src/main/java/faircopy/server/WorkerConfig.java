package faircopy.server;

import faircopy.org.InvitationMail;
import faircopy.org.InvitationMailer;
import faircopy.org.LoggingInvitationMailer;
import org.jooq.DSLContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("worker")
class WorkerConfig {

  @Bean
  InvitationMailer invitationMailer() {
    return new LoggingInvitationMailer();
  }

  @Bean
  InvitationMail invitationMail(DSLContext dsl, InvitationMailer mailer) {
    return new InvitationMail(dsl, mailer);
  }
}
