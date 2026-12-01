package ir.persian.rtlaichat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Compatibility access for the editor's per-view BiDi base direction across platform versions. */
final class EditorBidiDirection {
  private EditorBidiDirection() {
  }

  static boolean set(Object view, int wanted) throws ReflectiveOperationException {
    Field flags = findField(view.getClass(), "myBidiFlags");
    if (flags != null) {
      if (flags.getInt(view) == wanted) return false;
      flags.setInt(view, wanted);
      return true;
    }

    Field snapshotField = findField(view.getClass(), "mySnapshot");
    if (snapshotField == null) {
      throw new NoSuchFieldException("myBidiFlags or mySnapshot on " + view.getClass().getName());
    }
    Object snapshot = snapshotField.get(view);
    if (snapshot == null) return false;

    Method getFlags = findMethod(snapshot.getClass(), "bidiFlags");
    if (((Number)getFlags.invoke(snapshot)).intValue() == wanted) return false;
    Method withFlags = findMethod(snapshot.getClass(), "withBidiFlags", int.class);
    snapshotField.set(view, withFlags.invoke(snapshot, wanted));
    return true;
  }

  private static Field findField(Class<?> owner, String name) {
    for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
      try {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
      }
      catch (NoSuchFieldException ignored) {
      }
    }
    return null;
  }

  private static Method findMethod(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
    for (Class<?> type = owner; type != null; type = type.getSuperclass()) {
      try {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
      }
      catch (NoSuchMethodException ignored) {
      }
    }
    throw new NoSuchMethodException(name + " on " + owner.getName());
  }
}