package io.github.zhhhyyyyyy.hypervolumeanc.hook;

import android.content.Context;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

abstract class MiSoundPanelAdapter {
    static MiSoundPanelAdapter select(long versionCode, Class<?> controller) {
        if (versionCode == 261013 && MiSoundPanel261013.supports(controller)) {
            return new MiSoundPanel261013();
        }
        if (versionCode > 0 && versionCode < 261013 && MiSoundPanelLegacy.supports(controller)) {
            return new MiSoundPanelLegacy();
        }
        return null;
    }

    static boolean hasVoidMethod(Class<?> controller, String name) {
        try {
            Method method = controller.getDeclaredMethod(name);
            return method.getReturnType() == void.class && !Modifier.isStatic(method.getModifiers());
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    abstract void installHooks(XposedModule module, Class<?> controller);
    abstract Object createController(Class<?> controller, Context context) throws ReflectiveOperationException;
    abstract boolean expand(Object controller);
    abstract Object dismiss(XposedInterface.Chain chain, Object controller) throws Throwable;

    static Object callFactory(Class<?> controller, String name, Context context) throws ReflectiveOperationException {
        Method factory = controller.getDeclaredMethod(name, Context.class);
        factory.setAccessible(true);
        return factory.invoke(null, context);
    }
}
