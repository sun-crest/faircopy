package faircopy.spec.detail;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class OperationDetailsCodecTest {

  @Test
  void roundTripsOperationDetails() {
    OperationDetails details =
        new OperationDetails(
            List.of(new OperationParameter("petId", "path", true, "宠物 ID", "string (uuid)")),
            new OperationRequestBody(
                true,
                "请求体",
                List.of(
                    new OperationContent(
                        "application/json",
                        "CreatePet",
                        List.of(new OperationField("name", "string", true, "名称")),
                        "{\"name\": \"小白\"}"))),
            List.of(
                new OperationResponse(
                    "201",
                    "创建成功",
                    List.of(
                        new OperationContent(
                            "application/json",
                            "Pet",
                            List.of(new OperationField("id", "integer (int64)", true, null)),
                            null)))));

    OperationDetails decoded =
        OperationDetailsCodec.fromJson(OperationDetailsCodec.toJson(details));

    assertEquals(details, decoded);
    assertEquals(OperationDetails.empty(), OperationDetailsCodec.fromJson("{}"));
    assertEquals(OperationDetails.empty(), OperationDetailsCodec.fromJson(null));
  }
}
