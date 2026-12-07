package faircopy.org;

import com.github.kagkarlsson.scheduler.serializer.Serializer;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 邀请任务的载荷是邀请 id。 */
public final class InvitationIdSerializer implements Serializer {

  @Override
  public byte[] serialize(Object data) {
    if (!(data instanceof UUID id)) {
      throw new IllegalArgumentException("invitation id");
    }
    return id.toString().getBytes(StandardCharsets.UTF_8);
  }

  @Override
  public <T> T deserialize(Class<T> clazz, byte[] serializedData) {
    String text = new String(serializedData, StandardCharsets.UTF_8);
    return clazz.cast(UUID.fromString(text));
  }
}
