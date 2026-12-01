package ir.persian.rtlaichat;

import java.awt.Component;
import java.awt.Window;

/** Helpers to recognise supported JetBrains chat UIs and to detect RTL text. */
final class AiChatUi {
  /** Package of the JetBrains AI Assistant / Junie plugin ({@code com.intellij.ml.llm}). */
  private static final String AI_ASSISTANT_PACKAGE = "com.intellij.ml.llm.";
  /** Package of the JetBrains Air plugin ({@code com.intellij.air}). */
  private static final String AIR_PACKAGE = "com.intellij.air.";

  private AiChatUi() {
  }

  /**
   * @return {@code TRUE} if the component lives inside a supported chat UI, {@code FALSE} if it is attached to a window
   * and does not, {@code null} if it is not attached to a window yet (the answer is unknown).
   */
  static Boolean isInsideChatUi(Component component) {
    Component c = component;
    Component last = null;
    while (c != null) {
      if (isChatHostClass(c.getClass())) return Boolean.TRUE;
      last = c;
      c = c.getParent();
    }
    return last instanceof Window ? Boolean.FALSE : null;
  }

  private static boolean isChatHostClass(Class<?> type) {
    // Also look at superclasses: chat plugins often subclass platform components.
    for (Class<?> t = type; t != null && t != Object.class; t = t.getSuperclass()) {
      if (isChatHostClassName(t.getName())) return true;
      if (t.getName().startsWith("javax.swing.") || t.getName().startsWith("java.awt.")) return false;
    }
    return false;
  }

  static boolean isChatHostClassName(String className) {
    return className.startsWith(AI_ASSISTANT_PACKAGE) || className.startsWith(AIR_PACKAGE);
  }

  static boolean isComposePanel(Component component) {
    for (Class<?> t = component.getClass(); t != null && t != Object.class; t = t.getSuperclass()) {
      if (t.getName().equals("androidx.compose.ui.awt.ComposePanel")) return true;
    }
    return false;
  }

  /**
   * Same rule as the patched Compose text: RTL when the first strong character is RTL (HTML {@code dir="auto"})
   * or when most letters are RTL (so {@code "API رو چطوری صدا بزنم؟"} is RTL too).
   */
  static boolean isRtlText(CharSequence text) {
    int rtl = 0;
    int ltr = 0;
    for (int i = 0, n = text.length(); i < n; ) {
      int cp = Character.codePointAt(text, i);
      switch (Character.getDirectionality(cp)) {
        case Character.DIRECTIONALITY_RIGHT_TO_LEFT:
        case Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC:
          if (ltr == 0 && rtl == 0) return true;
          rtl++;
          break;
        case Character.DIRECTIONALITY_LEFT_TO_RIGHT:
          ltr++;
          break;
        default:
          break;
      }
      i += Character.charCount(cp);
    }
    return rtl > ltr;
  }
}
