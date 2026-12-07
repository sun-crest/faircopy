package faircopy.org;

import faircopy.identity.Columns;
import java.util.UUID;
import org.jooq.DSLContext;

/** 按邀请 id 读出信件并交给发送接口。发送不包在入队的那次事务里。 */
public final class InvitationMail {

  private final DSLContext dsl;
  private final InvitationMailer mailer;

  public InvitationMail(DSLContext dsl, InvitationMailer mailer) {
    this.dsl = dsl;
    this.mailer = mailer;
  }

  public void deliver(UUID invitationId) {
    InvitationLetter letter = load(invitationId);
    if (letter != null) {
      mailer.send(letter);
    }
  }

  private InvitationLetter load(UUID invitationId) {
    var row =
        dsl.select(
                Columns.uuid("invitation", "id"),
                Columns.text("invitation", "email"),
                Columns.text("organization", "name"),
                Columns.uuid("invitation", "existing_user_id"))
            .from(Columns.table("invitation"))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("invitation", "org_id")))
            .where(Columns.uuid("invitation", "id").eq(invitationId))
            .fetchOne();
    if (row == null) {
      return null;
    }
    return new InvitationLetter(
        row.get(Columns.uuid("invitation", "id")),
        row.get(Columns.text("invitation", "email")),
        row.get(Columns.text("organization", "name")),
        row.get(Columns.uuid("invitation", "existing_user_id")) != null);
  }
}
