package ir.persian.rtlaichat.agent;

import java.lang.instrument.Instrumentation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tiny java agent that is attached to the running IDE to obtain an {@link Instrumentation} instance.
 * It lives on the system class path, so patched Compose and Air renderer code can call its helpers.
 */
public final class RtlAgent {
  private static final Pattern HTML_TAG = Pattern.compile("(?is)<!--.*?-->|<![^>]*>|</?([a-z][a-z0-9]*)\\b[^>]*>");
  private static final Pattern CODE_TAG = Pattern.compile("(?is)<(pre|code)\\b[^>]*>");
  private static final Pattern CODE_BLOCK = Pattern.compile("(?is)<pre\\b[^>]*>.*?</pre\\s*>|<code\\b[^>]*>.*?</code\\s*>");
  private static final Pattern TAG = Pattern.compile("(?s)<[^>]*>");
  private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(?:[xX]([0-9a-fA-F]+)|([0-9]+));");
  private static final Pattern ATTRIBUTE = Pattern.compile("(?i)(\\s)([a-z][a-z0-9-]*)(\\s*=\\s*)(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)");
  public static volatile Instrumentation instrumentation;

  private RtlAgent() {
  }

  public static void agentmain(String args, Instrumentation inst) {
    instrumentation = inst;
  }

  public static void premain(String args, Instrumentation inst) {
    instrumentation = inst;
  }

  /**
   * True when a paragraph starts with an RTL letter or has more RTL than LTR letters.
   * The latter covers {@code "API رو چطوری صدا بزنم؟"}.
   */
  public static boolean mostlyRtl(CharSequence text) {
    int rtl = 0;
    int ltr = 0;
    for (int i = 0, n = text.length(); i < n; ) {
      int cp = Character.codePointAt(text, i);
      switch (Character.getDirectionality(cp)) {
        case Character.DIRECTIONALITY_RIGHT_TO_LEFT:
        case Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC:
          if (rtl == 0 && ltr == 0) return true;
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

  /** Adds per-block direction to the Markdown HTML rendered by Air. */
  public static String applyMarkdownHtml(String html) {
    if (html == null || html.isEmpty()) return html;
    html = applyCodeDirections(html);
    StringBuilder result = new StringBuilder(html);
    List<HtmlBlock> blocks = new ArrayList<>();
    Deque<HtmlBlock> openBlocks = new ArrayDeque<>();
    Matcher tags = HTML_TAG.matcher(html);
    while (tags.find()) {
      String tagName = tags.group(1);
      if (tagName == null) continue;
      String tag = tags.group();
      boolean closing = tag.startsWith("</");
      if (!isDirectionBlock(tagName)) continue;
      if (!closing) {
        if (!tag.endsWith("/>")) openBlocks.push(new HtmlBlock(tagName, tags.start(), tags.end()));
      }
      else {
        HtmlBlock open = null;
        while (!openBlocks.isEmpty()) {
          HtmlBlock candidate = openBlocks.pop();
          if (candidate.tagName.equalsIgnoreCase(tagName)) {
            open = candidate;
            break;
          }
        }
        if (open != null) {
          String content = html.substring(open.end, tags.start());
          String visibleText = visibleText(content);
          String direction = mostlyRtl(visibleText) ? "rtl" : "ltr";
          String alignment = direction.equals("rtl") ? "right" : "left";
          String openingTag = html.substring(open.start, open.end);
          String updatedTag = setAttribute(openingTag, "dir", direction);
          updatedTag = setAttribute(updatedTag, "align", alignment);
          blocks.add(open.withTag(updatedTag));
        }
      }
    }
    blocks.sort((first, second) -> Integer.compare(second.start, first.start));
    for (HtmlBlock block : blocks) {
      result.replace(block.start, block.end, block.updatedTag);
    }
    return result.toString();
  }

  private static String applyCodeDirections(String html) {
    Matcher tags = CODE_TAG.matcher(html);
    StringBuffer result = new StringBuffer();
    while (tags.find()) {
      String updatedTag = setAttribute(tags.group(), "dir", "ltr");
      if (tags.group(1).equalsIgnoreCase("pre")) updatedTag = setAttribute(updatedTag, "align", "left");
      tags.appendReplacement(result, Matcher.quoteReplacement(updatedTag));
    }
    tags.appendTail(result);
    return result.toString();
  }

  private static boolean isDirectionBlock(String tagName) {
    return tagName.equalsIgnoreCase("p") || tagName.equalsIgnoreCase("li")
           || tagName.matches("(?i)h[1-6]") || tagName.equalsIgnoreCase("td") || tagName.equalsIgnoreCase("th");
  }

  private static String visibleText(String html) {
    String withoutCode = CODE_BLOCK.matcher(html).replaceAll(" ");
    String text = TAG.matcher(withoutCode).replaceAll(" ")
      .replaceAll("(?i)&(?:nbsp|amp|lt|gt|quot|apos);", " ");
    Matcher entities = NUMERIC_ENTITY.matcher(text);
    StringBuffer decoded = new StringBuffer();
    while (entities.find()) {
      String replacement = entities.group(1) != null ? entities.group(1) : entities.group(2);
      int codePoint;
      try {
        codePoint = Integer.parseInt(replacement, entities.group(1) != null ? 16 : 10);
      }
      catch (NumberFormatException ignored) {
        codePoint = -1;
      }
      String decodedEntity = Character.isValidCodePoint(codePoint) ? new String(Character.toChars(codePoint)) : " ";
      entities.appendReplacement(decoded, Matcher.quoteReplacement(decodedEntity));
    }
    entities.appendTail(decoded);
    return decoded.toString();
  }

  private static String setAttribute(String tag, String name, String value) {
    Matcher attribute = ATTRIBUTE.matcher(tag);
    while (attribute.find()) {
      if (attribute.group(2).equalsIgnoreCase(name)) {
        return tag.substring(0, attribute.start()) + attribute.group(1) + attribute.group(2) + attribute.group(3)
               + "\"" + value + "\"" + tag.substring(attribute.end());
      }
    }
    return tag.substring(0, tag.length() - 1) + " " + name + "=\"" + value + "\">";
  }

  private static final class HtmlBlock {
    private final String tagName;
    private final int start;
    private final int end;
    private final String updatedTag;

    private HtmlBlock(String tagName, int start, int end) {
      this(tagName, start, end, null);
    }

    private HtmlBlock(String tagName, int start, int end, String updatedTag) {
      this.tagName = tagName;
      this.start = start;
      this.end = end;
      this.updatedTag = updatedTag;
    }

    private HtmlBlock withTag(String tag) {
      return new HtmlBlock(tagName, start, end, tag);
    }
  }
}
