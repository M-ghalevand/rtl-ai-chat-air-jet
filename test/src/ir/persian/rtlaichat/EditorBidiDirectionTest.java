package ir.persian.rtlaichat;

import java.awt.font.FontRenderContext;

/** Standalone regression checks for legacy and snapshot-based editor BiDi state. */
public final class EditorBidiDirectionTest {
  public static void main(String[] args) throws Exception {
    legacyViewUsesBidiFlags();
    snapshotViewUsesImmutableReplacement();
    platformSnapshotUsesImmutableReplacement();
    System.out.println("Editor BiDi direction checks passed");
  }

  private static void legacyViewUsesBidiFlags() throws Exception {
    LegacyView view = new LegacyView();
    if (!EditorBidiDirection.set(view, 1) || view.bidiFlags() != 1) {
      throw new AssertionError("Legacy view direction was not updated");
    }
    if (EditorBidiDirection.set(view, 1)) {
      throw new AssertionError("Unchanged legacy direction should not invalidate the view");
    }
  }

  private static void snapshotViewUsesImmutableReplacement() throws Exception {
    SnapshotView view = new SnapshotView();
    Snapshot original = view.snapshot();
    if (!EditorBidiDirection.set(view, 1) || view.snapshot().bidiFlags() != 1 || view.snapshot() == original) {
      throw new AssertionError("Snapshot-based view direction was not replaced");
    }
    if (EditorBidiDirection.set(view, 1)) {
      throw new AssertionError("Unchanged snapshot direction should not invalidate the view");
    }
  }

  private static void platformSnapshotUsesImmutableReplacement() throws Exception {
    Class<?> snapshotClass;
    try {
      snapshotClass = Class.forName("com.intellij.openapi.editor.impl.view.EditorViewSnapshot");
    }
    catch (ClassNotFoundException ignored) {
      return;
    }

    Object snapshot = snapshotClass.getConstructor(FontRenderContext.class, boolean.class)
      .newInstance(new FontRenderContext(null, true, true), false);
    PlatformSnapshotView view = new PlatformSnapshotView(snapshot);
    if (!EditorBidiDirection.set(view, 1)) {
      throw new AssertionError("Platform snapshot direction was not updated");
    }
    Object updated = view.snapshot();
    int flags = (Integer)snapshotClass.getMethod("bidiFlags").invoke(updated);
    if (flags != 1 || updated == snapshot) {
      throw new AssertionError("Platform snapshot did not retain the RTL direction");
    }
  }

  private static class LegacyBaseView {
    private int myBidiFlags = -2;

    int bidiFlags() {
      return myBidiFlags;
    }
  }

  private static final class LegacyView extends LegacyBaseView {
  }

  private static final class SnapshotView {
    private volatile Snapshot mySnapshot = new Snapshot(-2);

    Snapshot snapshot() {
      return mySnapshot;
    }
  }

  private static final class PlatformSnapshotView {
    private volatile Object mySnapshot;

    private PlatformSnapshotView(Object snapshot) {
      mySnapshot = snapshot;
    }

    Object snapshot() {
      return mySnapshot;
    }
  }

  private static final class Snapshot {
    private final int flags;

    private Snapshot(int flags) {
      this.flags = flags;
    }

    public int bidiFlags() {
      return flags;
    }

    public Snapshot withBidiFlags(int value) {
      return new Snapshot(value);
    }
  }
}