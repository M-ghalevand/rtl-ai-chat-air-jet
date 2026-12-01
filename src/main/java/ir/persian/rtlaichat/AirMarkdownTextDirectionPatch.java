package ir.persian.rtlaichat;

import com.intellij.openapi.diagnostic.Logger;
import org.jetbrains.org.objectweb.asm.ClassReader;
import org.jetbrains.org.objectweb.asm.ClassVisitor;
import org.jetbrains.org.objectweb.asm.ClassWriter;
import org.jetbrains.org.objectweb.asm.MethodVisitor;
import org.jetbrains.org.objectweb.asm.Opcodes;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/** Patches the HTML produced by Air's Markdown renderer with per-block text direction. */
final class AirMarkdownTextDirectionPatch {
  private static final Logger LOG = Logger.getInstance(AirMarkdownTextDirectionPatch.class);
  private static final String TARGET = "com/intellij/air/frontend/session/view/gui/ui/markdown/MarkdownPanel";
  private static final String AGENT_CLASS = "ir/persian/rtlaichat/agent/RtlAgent";
  private static final int ASM_API = Opcodes.ASM9;

  private static ClassFileTransformer transformer;
  private static volatile boolean patched;

  private AirMarkdownTextDirectionPatch() {
  }

  static synchronized boolean isEnabled() {
    return transformer != null;
  }

  static boolean isPatched() {
    return patched;
  }

  static synchronized void setEnabled(boolean enabled) throws Exception {
    if (enabled == (transformer != null)) return;
    Instrumentation instrumentation = AgentLoader.get();
    if (enabled) {
      transformer = new Transformer();
      instrumentation.addTransformer(transformer, true);
    }
    else {
      instrumentation.removeTransformer(transformer);
      transformer = null;
      patched = false;
    }
    for (Class<?> type : instrumentation.getAllLoadedClasses()) {
      if (TARGET.equals(type.getName().replace('.', '/')) && instrumentation.isModifiableClass(type)) {
        instrumentation.retransformClasses(type);
      }
    }
  }

  private static final class Transformer implements ClassFileTransformer {
    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined,
                            ProtectionDomain protectionDomain, byte[] classfileBuffer) {
      if (!TARGET.equals(className) || !canSeeAgent(loader)) return null;
      try {
        byte[] result = patchRenderHtml(classfileBuffer);
        if (result != null) patched = true;
        LOG.info((result != null ? "Patched " : "Left unchanged (unexpected shape) ") + className);
        return result;
      }
      catch (Throwable t) {
        LOG.warn("Failed to patch " + className, t);
        return null;
      }
    }
  }

  private static boolean canSeeAgent(ClassLoader loader) {
    if (loader == null) return false;
    try {
      Class<?> agent = Class.forName(AGENT_CLASS.replace('/', '.'), false, loader);
      return agent.getClassLoader() == ClassLoader.getSystemClassLoader();
    }
    catch (Throwable ignored) {
      return false;
    }
  }

  static byte[] patchRenderHtml(byte[] classBytes) {
    ClassReader reader = new ClassReader(classBytes);
    ClassWriter writer = new ClassWriter(reader, 0);
    boolean[] found = new boolean[1];
    reader.accept(new ClassVisitor(ASM_API, writer) {
      @Override
      public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        MethodVisitor visitor = super.visitMethod(access, name, descriptor, signature, exceptions);
        if (!"renderHtml".equals(name) || !"(Ljava/lang/String;)Ljava/lang/String;".equals(descriptor)) return visitor;
        found[0] = true;
        return new MethodVisitor(ASM_API, visitor) {
          @Override
          public void visitInsn(int opcode) {
            if (opcode == Opcodes.ARETURN) {
              super.visitMethodInsn(Opcodes.INVOKESTATIC, AGENT_CLASS, "applyMarkdownHtml",
                                   "(Ljava/lang/String;)Ljava/lang/String;", false);
            }
            super.visitInsn(opcode);
          }
        };
      }
    }, 0);
    return found[0] ? writer.toByteArray() : null;
  }
}