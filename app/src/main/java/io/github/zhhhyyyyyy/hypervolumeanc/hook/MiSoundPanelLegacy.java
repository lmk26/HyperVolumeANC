package io.github.zhhhyyyyyy.hypervolumeanc.hook;

import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.STATUS_EXPANDED;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.STATUS_IDLE;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.animateDismiss;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.callMethod;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.findMethod;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getApcList;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getColumnsList;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getMediaVolumePageView;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getStatus;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.getViewPager2;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.hookAfterControllerMethod;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.hookDismiss;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.isEmpty;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.readField;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.setStatus;
import static io.github.zhhhyyyyyy.hypervolumeanc.hook.MiSoundAppVolumeHook.setupCardLayout;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import android.view.WindowManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

final class MiSoundPanelLegacy extends MiSoundPanelAdapter {
    static boolean supports(Class<?> controller) {
        return hasVoidMethod(controller, "y");
    }

    @Override
    void installHooks(XposedModule module, Class<?> type) {
        hookAfterControllerMethod(module, type, "n", MiSoundAppVolumeHook::onPanelInflated);
        hookAfterControllerMethod(module, type, "y", MiSoundAppVolumeHook::onPanelShown);
        hookAfterControllerMethod(module, type, "u", MiSoundPanelLegacy::clearInactiveColumns);
        hookDismiss(module, type, "g", this);
    }

    @Override
    Object createController(Class<?> type, Context context) throws ReflectiveOperationException {
        return callFactory(type, "j", context);
    }

    private static void clearInactiveColumns(Object controller) {
        if (isEmpty(getApcList(controller))) {
            List<Object> columns = getColumnsList(controller);
            if (columns != null) {
                columns.clear();
            }
        }
    }

    @Override
    boolean expand(Object controller) {
        Method show = findMethod(controller.getClass(), "y", 0);
        if (show == null) {
            // 混淆映射不一致时不做任何猜测性读写，直接走悬浮球点击回退。
            return false;
        }
        try {
            if (getStatus(controller) == STATUS_EXPANDED) {
                return true;
            }
            setStatus(controller, STATUS_IDLE);
            Method refresh = findMethod(controller.getClass(), "u", 0);
            if (refresh != null) {
                refresh.invoke(controller);
            }
            if (isEmpty(getApcList(controller))) {
                List<Object> columns = getColumnsList(controller);
                if (columns != null) {
                    columns.clear();
                }
            }
            List<Object> columns = getColumnsList(controller);
            boolean addedFallback = false;
            if (isEmpty(columns)) {
                Method addMedia = findMethod(controller.getClass(), "f", 0);
                if (addMedia != null) {
                    addMedia.invoke(controller);
                    addedFallback = true;
                }
            }
            View viewPager = getViewPager2(controller);
            if (viewPager != null) {
                Object adapter = callMethod(viewPager, "getAdapter");
                if (adapter == null || addedFallback) {
                    Method initAdapter = findMethod(controller.getClass(), "m", 0);
                    if (initAdapter != null) {
                        initAdapter.invoke(controller);
                    }
                }
                viewPager.setVisibility(View.VISIBLE);
            }
            ViewGroup pageView = getMediaVolumePageView(controller);
            if (pageView != null) {
                setupCardLayout(pageView, controller);
            }
            setStatus(controller, STATUS_IDLE);
            show.invoke(controller);
            HookLog.i("expanded app volume panel status=" + getStatus(controller));
            return true;
        } catch (Throwable error) {
            HookLog.w("failed to expand the app volume panel directly", error);
            return false;
        }
    }

    @Override
    Object dismiss(XposedInterface.Chain chain, Object controller) {
        setStatus(controller, 301);
        animateDismiss(controller);
        Handler handler = getHandler(controller);
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }
        handler.postDelayed(() -> finishLegacyDismiss(controller), 200L);
        return null;
    }

    private static void finishLegacyDismiss(Object controller) {
        try {
            Method cleanup = findMethod(controller.getClass(), "p", 0);
            if (cleanup != null) {
                cleanup.invoke(controller);
            }
        } catch (Throwable error) {
            HookLog.w("controller cleanup during dismiss failed", error);
        }
        try {
            ViewGroup pageView = getMediaVolumePageView(controller);
            if (pageView != null && pageView.isAttachedToWindow()) {
                WindowManager manager = getWindowManager(controller);
                if (manager == null
                        && pageView.getContext() != null) {
                    manager = (WindowManager) pageView.getContext()
                            .getSystemService(Context.WINDOW_SERVICE);
                }
                if (manager != null) {
                    manager.removeViewImmediate(pageView);
                }
            }
        } catch (Throwable error) {
            HookLog.w("removing the app volume page view failed", error);
        }
        setStatus(controller, STATUS_IDLE);
    }

    private static WindowManager getWindowManager(Object controller) {
        if (controller == null) {
            return null;
        }
        for (Field field : controller.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    || !WindowManager.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(controller);
                if (value instanceof WindowManager manager) {
                    return manager;
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }

    private static Handler getHandler(Object controller) {
        if (controller == null) {
            return null;
        }
        Object named = readField(controller, "x");
        if (named instanceof Handler handler) {
            return handler;
        }
        for (Field field : controller.getClass().getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    || !Handler.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(controller);
                if (value instanceof Handler handler) {
                    return handler;
                }
            } catch (Throwable ignored) {
                return null;
            }
        }
        return null;
    }
}
