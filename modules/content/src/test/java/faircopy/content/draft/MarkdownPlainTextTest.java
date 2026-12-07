package faircopy.content.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MarkdownPlainTextTest {

  @Test
  void extractsReadableText() {
    assertEquals(
        "Title Hello world Docs",
        MarkdownPlainText.extract("# Title\n\nHello **world**\n\n[Docs](./x)"));
  }

  @Test
  void emptyStaysEmpty() {
    assertEquals("", MarkdownPlainText.extract(""));
    assertEquals("", MarkdownPlainText.extract(null));
  }
}
