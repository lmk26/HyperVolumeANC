package io.github.zhhhyyyyyy.hypervolumeanc.hook;

import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.STATUS_EXPANDED;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.STATUS_IDLE;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.animateDismiss;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.findMethod;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getApcList;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getColumnsList;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getMediaVolumePageView;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getStatus;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.hookAfterControllerMethod;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.hookDismiss;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.isEmpty;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.setStatus;

import android.content.Context;
import android.view.ViewGroup;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

final class MiSoundPanel261013 extends MiSoundPanelAdapter {
    static boolean supports(Class<?> controller) {
        try {
            Method factory = controller.getDeclaredMethod("k", Context.class);
            if (!Modifier.isStatic(factory.getModifiers()) || factory.getReturnType() != controller) {
                return false;
            }
            for (String name : new String[]{"z", "v", "o", "n", "h", "f"}) {
                if (!hasVoidMethod(controller, name)) {
                    return false;
                }
            }
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    @Override
    void installHooks(XposedModule module, Class<?> type) {
        hookAfterControllerMethod(module, type, "o", MiSoundAppVolumeHook::onPanelInflated);
        hookAfterControllerMethod(module, type, "z", MiSoundAppVolumeHook::onPanelShown);
        hookDismiss(module, type, "h", this);
    }

    @Override
    Object createController(Class<?> type, Context context) throws ReflectiveOperationException {
        return callFactory(type, "k", context);
    }

    @Override
    boolean expand(Object controller) {
        try {
            ViewGroup page = getMediaVolumePageView(controller);
            if (page != null && page.isAttachedToWindow()) {
                return true;
            }
            Class<?> type = controller.getClass();
            findMethod(type, "v", 0).invoke(controller);
            List<Object> columns = getColumnsList(controller);
            if (columns == null) {
                return false;
            }
            if (isEmpty(getApcList(controller))) {
                columns.clear();
            }
            if (columns.isEmpty()) {
                findMethod(type, "f", 0).invoke(controller);
            }
            // 原生适配器在构造时复制当前音量列。每次点击重新创建页面，避免沿用暂停前的滑块。
            findMethod(type, "o", 0).invoke(controller);
            findMethod(type, "n", 0).invoke(controller);
            setStatus(controller, STATUS_IDLE);
            findMethod(type, "z", 0).invoke(controller);
            HookLog.i("expanded app volume panel status=" + getStatus(controller));
            return getStatus(controller) == STATUS_EXPANDED;
        } catch (Throwable error) {
            HookLog.w("failed to expand the app volume panel directly", error);
            return false;
        }
    }

    @Override
    Object dismiss(XposedInterface.Chain chain, Object controller) throws Throwable {
        Object result = chain.proceed();
        animateDismiss(controller);
        return result;
    }
}
