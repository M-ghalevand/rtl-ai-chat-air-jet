package ir.persian.rtlaichat;

import ir.persian.rtlaichat.agent.RtlAgent;
import org.jetbrains.org.objectweb.asm.ClassReader;
import org.jetbrains.org.objectweb.asm.ClassVisitor;
import org.jetbrains.org.objectweb.asm.ClassWriter;
import org.jetbrains.org.objectweb.asm.MethodVisitor;
import org.jetbrains.org.objectweb.asm.Opcodes;

import java.io.InputStream;

/** Standalone checks for Air's Markdown HTML and renderer patch. */
public final class AirMarkdownTextDirectionTest {
  public static void main(String[] args) throws Exception {
    verifyHtmlDirection();
    verifyRendererPatch();
    verifyInstalledAirRendererIfAvailable();
    System.out.println("Air Markdown direction checks passed");
  }

  private static void verifyHtmlDirection() {
    String html = "<html><body>"
                  + "<p>سلام دنیا</p>"
                  + "<p>Push <code>HEAD</code> موفق بود و این تغییر با موفقیت ثبت شد.</p>"
                  + "<p>English response with <code>RTL?</code></p>"
                  + "<pre><code>val answer = 42;</code></pre>"
                  + "<ul><li>آیتم فارسی<ul><li>nested English</li></ul></li></ul>"
                  + "</body></html>";
    String result = RtlAgent.applyMarkdownHtml(html);
    assertContains(result, "<p dir=\"rtl\" align=\"right\">سلام دنیا</p>");
    assertContains(result, "<p dir=\"rtl\" align=\"right\">Push <code dir=\"ltr\">HEAD</code>");
    assertContains(result, "<p dir=\"ltr\" align=\"left\">English response");
    assertContains(result, "<pre dir=\"ltr\" align=\"left\"><code dir=\"ltr\">");
    assertContains(result, "<li dir=\"rtl\" align=\"right\">آیتم فارسی");
    assertContains(result, "<li dir=\"ltr\" align=\"left\">nested English");
    if (!result.equals(RtlAgent.applyMarkdownHtml(result))) {
      throw new AssertionError("Applying HTML direction twice should be stable");
    }
  }

  private static void verifyRendererPatch() throws Exception {
    ClassWriter writer = new ClassWriter(0);
    writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "example/MarkdownPanel", null, "java/lang/Object", null);
    MethodVisitor constructor = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
    constructor.visitCode();
    constructor.visitVarInsn(Opcodes.ALOAD, 0);
    constructor.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
    constructor.visitInsn(Opcodes.RETURN);
    constructor.visitMaxs(1, 1);
    constructor.visitEnd();
    MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "renderHtml", "(Ljava/lang/String;)Ljava/lang/String;",
                                             null, null);
    method.visitCode();
    method.visitVarInsn(Opcodes.ALOAD, 1);
    method.visitInsn(Opcodes.ARETURN);
    method.visitMaxs(1, 2);
    method.visitEnd();
    writer.visitEnd();

    byte[] patched = AirMarkdownTextDirectionPatch.patchRenderHtml(writer.toByteArray());
    if (patched == null) throw new AssertionError("Air renderHtml method was not patched");
    boolean[] helperCallFound = {false};
    new ClassReader(patched).accept(new ClassVisitor(Opcodes.ASM9) {
      @Override
      public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        if (!"renderHtml".equals(name)) return null;
        return new MethodVisitor(Opcodes.ASM9) {
          @Override
          public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean isInterface) {
            if (owner.equals("ir/persian/rtlaichat/agent/RtlAgent") && method.equals("applyMarkdownHtml")) {
              helperCallFound[0] = true;
            }
          }
        };
      }
    }, 0);
    if (!helperCallFound[0]) throw new AssertionError("Renderer does not call the HTML direction helper");

    Class<?> fixtureClass = new FixtureClassLoader(AirMarkdownTextDirectionTest.class.getClassLoader()).define(patched);
    Object fixture = fixtureClass.getDeclaredConstructor().newInstance();
    String output = (String)fixtureClass.getMethod("renderHtml", String.class).invoke(fixture, "<p>سلام دنیا</p>");
    assertContains(output, "<p dir=\"rtl\" align=\"right\">سلام دنیا</p>");
  }

  private static void verifyInstalledAirRendererIfAvailable() throws Exception {
    String classResource = "com/intellij/air/frontend/session/view/gui/ui/markdown/MarkdownPanel.class";
    try (InputStream classFile = ClassLoader.getSystemResourceAsStream(classResource)) {
      if (classFile == null) {
        System.out.println("Air renderer not on test classpath; synthetic renderer checked instead");
        return;
      }
      if (AirMarkdownTextDirectionPatch.patchRenderHtml(classFile.readAllBytes()) == null) {
        throw new AssertionError("Installed Air MarkdownPanel.renderHtml method was not patched");
      }
      System.out.println("Installed Air MarkdownPanel renderer verified");
    }
  }

  private static void assertContains(String text, String expected) {
    if (!text.contains(expected)) throw new AssertionError("Missing: " + expected + "\nActual: " + text);
  }

  private static final class FixtureClassLoader extends ClassLoader {
    private FixtureClassLoader(ClassLoader parent) {
      super(parent);
    }

    private Class<?> define(byte[] bytes) {
      return defineClass("example.MarkdownPanel", bytes, 0, bytes.length);
    }
  }
}