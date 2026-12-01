package ir.persian.rtlaichat;

/** Small standalone checks for identifying the chat host packages. */
public final class AiChatUiHostTest {
  public static void main(String[] args) {
    assertHost("com.intellij.ml.llm.chat.ChatPanel", true);
    assertHost("com.intellij.air.ui.ChatPanel", true);
    assertHost("com.intellij.air", false);
    assertHost("com.intellij.airplane.ChatPanel", false);
    assertHost("com.intellij.openapi.wm.ToolWindow", false);
    System.out.println("Chat host checks passed");
  }

  private static void assertHost(String className, boolean expected) {
    boolean actual = AiChatUi.isChatHostClassName(className);
    if (actual != expected) {
      throw new AssertionError(className + ": expected " + expected + ", got " + actual);
    }
  }
}