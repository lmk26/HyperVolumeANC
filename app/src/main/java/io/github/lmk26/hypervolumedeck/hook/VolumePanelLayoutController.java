package io.github.lmk26.hypervolumedeck.hook;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Insets;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 统一管理音量面板的组件排序（支持移到音量条上方/下方）、屏幕垂直偏移位置与拉伸动画同步。
 */
final class VolumePanelLayoutController {
    private static final String PLUGIN_PACKAGE = "miui.systemui.plugin";
    private static final String TOP_BUTTONS_TAG = "hypervolumedeck:top-buttons-layout";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static WeakReference<ViewGroup> dialogViewRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> ringerLayoutRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> stateLayoutRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> buttonLayoutRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> volumeContainerRef = new WeakReference<>(null);
    private static WeakReference<ViewGroup> topButtonsLayoutRef = new WeakReference<>(null);
    private static WeakReference<View> nativeDividerRef = new WeakReference<>(null);
    private static WeakReference<View> silentRowRef = new WeakReference<>(null);
    private static WeakReference<View> dndRowRef = new WeakReference<>(null);
    private static WeakReference<View> ancRowRef = new WeakReference<>(null);
    private static WeakReference<View> appVolumeRowRef = new WeakReference<>(null);
    private static WeakReference<Object> showHideAnimatorRef = new WeakReference<>(null);
    private static WeakReference<View> showHideAnimatorViewRef = new WeakReference<>(null);

    private static volatile boolean settingsAttached;
    private static volatile boolean lastExpandedState;
    private static volatile float rawVolY;
    private static volatile float rawRingerY;
    private static volatile float rawDndY;

    private VolumePanelLayoutController() {
    }

    static void attach(View dialogCandidate, ViewGroup ringerCandidate) {
        ViewGroup dialog = dialogCandidate instanceof ViewGroup group ? group : null;
        if (dialog == null && ringerCandidate != null
                && ringerCandidate.getParent() instanceof ViewGroup parent) {
            dialog = parent;
        }
        if (dialog == null) {
            return;
        }
        if (ringerCandidate == null) {
            View foundRinger = find(dialog, "miui_volume_ringer_layout");
            if (foundRinger instanceof ViewGroup group) {
                ringerCandidate = group;
            }
        }
        if (ringerCandidate == null) {
            return;
        }

        dialogViewRef = new WeakReference<>(dialog);
        ringerLayoutRef = new WeakReference<>(ringerCandidate);
        volumeContainerRef = new WeakReference<>(findGroup(dialog, "volume_dialog_container"));
        stateLayoutRef = new WeakReference<>(findGroup(ringerCandidate, "miui_ringer_state_layout"));
        buttonLayoutRef = new WeakReference<>(findGroup(ringerCandidate, "miui_ringer_btn_layout"));
        nativeDividerRef = new WeakReference<>(find(ringerCandidate, "miui_volume_ringer_divider"));
        // 排到音量条上方的原生行仍属于当前面板，但已经移出了 ringer 容器。
        silentRowRef = new WeakReference<>(find(dialog, "ringer_layout"));
        dndRowRef = new WeakReference<>(find(dialog, "dnd_layout"));
        ancRowRef = new WeakReference<>(VolumeButtonInjector.getAncRow(ringerCandidate));
        appVolumeRowRef = new WeakReference<>(MediaVolumeEntry.findEntry(dialog));
        topButtonsLayoutRef = new WeakReference<>(null);
        ensureTopContainer(dialog);
        ensureSettingsListener(dialog.getContext());
    }

    private static ViewGroup findGroup(View root, String name) {
        return find(root, name) instanceof ViewGroup group ? group : null;
    }

    static boolean isManagedButtonParent(ViewParent parent) {
        if (parent == null) {
            return false;
        }
        return parent == buttonLayoutRef.get() || parent == topButtonsLayoutRef.get();
    }

    static View getSilentRow() {
        return silentRowRef.get();
    }

    static View getDndRow() {
        return dndRowRef.get();
    }

    static void attachShowHideAnimator(Object animator, View volumeView) {
        if (animator != null && volumeView != null) {
            showHideAnimatorRef = new WeakReference<>(animator);
            showHideAnimatorViewRef = new WeakReference<>(volumeView);
            syncShowHideAnimator();
        }
    }

    static void onBeforeUpdateStateToExpand(View dialogView, boolean expanded) {
        attach(dialogView, null);
        if (expanded && dialogView != null) {
            applyLayout(dialogView, true);
        }
    }

    static void onBeforeExpandCollapsedInit(View volumeView) {
        attach(volumeView, null);
        if (volumeView == dialogViewRef.get()) {
            ensureNativeButtonsInRingerLayout();
        }
    }

    static void onAfterExpandCollapsedInit(View volumeView) {
        attach(volumeView, null);
        reapplyLayout(volumeView);
    }

    static void onPrepareShow(View dialogView, boolean expanded) {
        applyLayout(dialogView, expanded);
        refreshCustomPanelPosition();
    }

    static void reapplyLayout(View dialog) {
        if (dialog != null) {
            applyLayout(dialog, isExpanded(dialog, lastExpandedState));
        }
    }

    static void reapplyCurrentLayout() {
        ViewGroup dialog = dialogViewRef.get();
        if (dialog == null) {
            return;
        }
        boolean expanded = isExpanded(dialog, lastExpandedState);
        lastExpandedState = expanded;
        applyLayout(dialog, expanded);
    }

    static void onButtonVisibilityChanged() {
        ViewGroup dialog = dialogViewRef.get();
        if (dialog == null) {
            return;
        }
        boolean expanded = isExpanded(dialog, lastExpandedState);
        lastExpandedState = expanded;
        applyLayout(dialog, expanded);
        refreshCustomPanelPosition();
    }

    static void applyLayout(View dialogCandidate, boolean expanded) {
        ViewGroup dialog = dialogCandidate instanceof ViewGroup group ? group : dialogViewRef.get();
        if (dialog == null) {
            return;
        }
        if (dialog != dialogViewRef.get()) {
            attach(dialog, null);
            if (dialog != dialogViewRef.get()) {
                return;
            }
        }
        lastExpandedState = expanded;
        ViewGroup ringerLayout = ringerLayoutRef.get();
        ViewGroup stateLayout = stateLayoutRef.get();
        ViewGroup buttonLayout = buttonLayoutRef.get();
        if (ringerLayout == null || buttonLayout == null) {
            return;
        }

        // 系统按键刷新面板状态时会重新应用容器尺寸，排序后按实际子项重新测量。
        setWrapContentHeight(ringerLayout);
        setWrapContentHeight(stateLayout);

        boolean needDialog = needShowDialog(dialog);
        Context context = dialog.getContext();
        View silent = silentRowRef.get();
        View dnd = dndRowRef.get();
        View anc = ancRowRef.get();
        View appVol = appVolumeRowRef.get();
        View nativeDivider = nativeDividerRef.get();

        if (nativeDivider != null && nativeDivider.getVisibility() != View.GONE) {
            nativeDivider.setVisibility(View.GONE);
        }

        List<String> order = HyperVolumeDeckSettings.componentOrder();
        if (!needDialog || expanded) {
            ViewGroup topContainer = topButtonsLayoutRef.get();
            if (topContainer != null) {
                topContainer.setVisibility(View.GONE);
                setBottomMargin(topContainer, 0);
            }
            List<View> expandedOrder = new ArrayList<>(4);
            for (String id : order) {
                View btn = buttonForId(id, silent, dnd, anc, appVol);
                if (btn != null && !HyperVolumeDeckSettings.COMPONENT_APP_VOLUME.equals(id)) {
                    expandedOrder.add(btn);
                }
            }
            // 分应用音量在展开态隐藏，仍保留在原容器内以维持引用完整。
            if (appVol != null && !expandedOrder.contains(appVol)) {
                expandedOrder.add(appVol);
            }
            syncButtonContainer(buttonLayout, expandedOrder,
                    expandedGap(context, needDialog), nativeDivider);
            if (stateLayout != null && stateLayout.getVisibility() != View.VISIBLE) {
                stateLayout.setVisibility(View.VISIBLE);
            }
            syncShowHideAnimator();
            return;
        }

        // 折叠态普通音量面板：根据音量条的位置拆成上下两组。
        ViewGroup topContainer = ensureTopContainer(dialog);
        int volumeIndex = order.indexOf(HyperVolumeDeckSettings.COMPONENT_VOLUME);
        if (volumeIndex < 0) {
            volumeIndex = 1;
        }

        List<View> aboveButtons = new ArrayList<>();
        List<View> belowButtons = new ArrayList<>();
        for (int index = 0; index < order.size(); index++) {
            String id = order.get(index);
            if (HyperVolumeDeckSettings.COMPONENT_VOLUME.equals(id)) {
                continue;
            }
            View btn = buttonForId(id, silent, dnd, anc, appVol);
            if (btn == null) {
                continue;
            }
            if (index < volumeIndex) {
                aboveButtons.add(btn);
            } else {
                belowButtons.add(btn);
            }
        }

        int gap = collapsedGap(context);
        if (topContainer != null) {
            boolean hasAbove = syncButtonContainer(topContainer, aboveButtons, gap, null);
            topContainer.setVisibility(hasAbove ? View.VISIBLE : View.GONE);
            setBottomMargin(topContainer, hasAbove ? gap : 0);
        }

        boolean hasBelow = syncButtonContainer(buttonLayout, belowButtons, gap, nativeDivider);
        if (stateLayout != null) {
            stateLayout.setVisibility(hasBelow ? View.VISIBLE : View.GONE);
        }
        setTopMargin(ringerLayout, hasBelow ? gap : 0);

        syncShowHideAnimator();
    }

    /**
     * VolumeExpandCollapsedAnimator.initView 会通过 mRingerModeLayout.findViewById 查找
     * ringer_layout 与 dnd_layout，执行前必须保证二者在 mRingerModeLayout 内。
     */
    private static void ensureNativeButtonsInRingerLayout() {
        ViewGroup buttonLayout = buttonLayoutRef.get();
        if (buttonLayout == null) {
            return;
        }
        View silent = silentRowRef.get();
        View dnd = dndRowRef.get();
        if (silent != null && silent.getParent() != buttonLayout) {
            reparent(silent, buttonLayout, 0);
        }
        if (dnd != null && dnd.getParent() != buttonLayout) {
            reparent(dnd, buttonLayout, Math.min(1, buttonLayout.getChildCount()));
        }
    }

    /**
     * 计算普通音量面板的顶部边距（0 为最上，50 为居中，100 为最下）。
     * 返回 -1 表示不接管（例如控制中心内的音量面板）。
     */
    static int computeMarginTop(Context context, boolean needShowDialog,
            boolean isExpanded, int screenHeight, int panelHeight) {
        if (!needShowDialog || context == null
                || !HyperVolumeDeckSettings.hasCustomPanelVerticalPosition()) {
            return -1;
        }
        int totalHeight = screenHeight > 0
                ? screenHeight
                : context.getResources().getDisplayMetrics().heightPixels;
        if (totalHeight <= 0) {
            return -1;
        }

        boolean landscape = context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int[] safeInsets = resolveSafeVerticalInsets(context, landscape);
        int safeTop = safeInsets[0];
        int safeBottom = safeInsets[1];

        int effectiveHeight;
        if (isExpanded) {
            effectiveHeight = panelHeight > 0
                    ? panelHeight
                    : dimension(context, "o3_miui_volume_background_height_expanded", 344)
                            + VolumeButtonInjector.expandedHeightExtra();
        } else {
            effectiveHeight = measureCollapsedTotalHeight(context);
        }

        int travel = Math.max(0, totalHeight - safeTop - safeBottom - effectiveHeight);
        float ratio = HyperVolumeDeckSettings.panelVerticalPosition() / 100.0f;
        int marginTop = safeTop + Math.round(travel * ratio);

        HookDiagnostics.ok("sysui_position", "音量面板垂直位置",
                "偏移=" + HyperVolumeDeckSettings.panelVerticalPosition()
                        + "% · marginTop=" + marginTop + "px (总高=" + totalHeight
                        + ", 面板=" + effectiveHeight + ")");
        return marginTop;
    }

    private static void refreshCustomPanelPosition() {
        if (HyperVolumeDeckSettings.hasCustomPanelVerticalPosition()) {
            refreshPanelPosition();
        }
    }

    static void refreshPanelPosition() {
        ViewGroup dialog = dialogViewRef.get();
        if (dialog == null || !dialog.isAttachedToWindow() || !needShowDialog(dialog)) {
            return;
        }
        dialog.post(() -> {
            ViewGroup active = dialogViewRef.get();
            if (active == null || !active.isAttachedToWindow()) {
                return;
            }
            if (isExpandCollapsedAnimating(active)) {
                return;
            }
            try {
                Method updateSize = active.getClass().getDeclaredMethod("updateVolumePanelSize");
                updateSize.setAccessible(true);
                updateSize.invoke(active);
                active.requestLayout();
            } catch (Throwable error) {
                HookLog.w("failed to refresh panel vertical position", error);
            }
        });
    }

    // ------------------------------------------------------------ 触底 / 拖拽弹性位移

    static void onSlideVolY(float prevY, float nextY) {
        rawVolY += (nextY - prevY);
        applySlideTranslations();
    }

    static void onSlideRingerY(float prevY, float nextY) {
        rawRingerY += (nextY - prevY);
        applySlideTranslations();
    }

    static void onSlideDndY(float prevY, float nextY) {
        rawDndY += (nextY - prevY);
        applySlideTranslations();
    }

    static void onSlideScale() {
        View silent = silentRowRef.get();
        if (silent == null) {
            return;
        }
        float scale = silent.getScaleX();
        View anc = ancRowRef.get();
        if (anc != null && anc.getVisibility() == View.VISIBLE) {
            anc.setScaleX(scale);
            anc.setScaleY(scale);
        }
        View appVol = appVolumeRowRef.get();
        if (appVol != null && appVol.getVisibility() == View.VISIBLE) {
            appVol.setScaleX(scale);
            appVol.setScaleY(scale);
        }
    }

    static void onSlideReset() {
        rawVolY = 0f;
        rawRingerY = 0f;
        rawDndY = 0f;
        resetButtonTransform(silentRowRef.get());
        resetButtonTransform(dndRowRef.get());
        resetButtonTransform(ancRowRef.get());
        resetButtonTransform(appVolumeRowRef.get());
    }

    private static void resetButtonTransform(View button) {
        if (button != null) {
            button.setTranslationY(0f);
            button.setScaleX(1f);
            button.setScaleY(1f);
        }
    }

    private static void applySlideTranslations() {
        ViewGroup dialog = dialogViewRef.get();
        if (dialog == null || isExpanded(dialog, lastExpandedState)) {
            return;
        }
        View silent = silentRowRef.get();
        View dnd = dndRowRef.get();
        View anc = ancRowRef.get();
        View appVol = appVolumeRowRef.get();

        List<String> order = HyperVolumeDeckSettings.componentOrder();
        int volumeIndex = order.indexOf(HyperVolumeDeckSettings.COMPONENT_VOLUME);
        if (volumeIndex < 0) {
            volumeIndex = 1;
        }

        List<View> aboveVisible = new ArrayList<>();
        for (int index = volumeIndex - 1; index >= 0; index--) {
            View btn = buttonForId(order.get(index), silent, dnd, anc, appVol);
            if (btn != null && btn.getVisibility() == View.VISIBLE) {
                aboveVisible.add(btn);
            }
        }
        List<View> belowVisible = new ArrayList<>();
        for (int index = volumeIndex + 1; index < order.size(); index++) {
            View btn = buttonForId(order.get(index), silent, dnd, anc, appVol);
            if (btn != null && btn.getVisibility() == View.VISIBLE) {
                belowVisible.add(btn);
            }
        }

        float step = rawDndY - rawRingerY;
        if (Math.abs(step) < 0.01f) {
            step = rawRingerY - rawVolY;
        }
        float firstGap = rawRingerY - rawVolY;

        for (int slot = 0; slot < belowVisible.size(); slot++) {
            float y = switch (slot) {
                case 0 -> rawRingerY;
                case 1 -> rawDndY;
                default -> rawDndY + (slot - 1) * step;
            };
            belowVisible.get(slot).setTranslationY(y);
        }
        for (int slot = 0; slot < aboveVisible.size(); slot++) {
            float offset = slot == 0 ? firstGap : firstGap + slot * step;
            float candidate = rawVolY - offset;
            // 防止上方按钮向下越过音量条或向上被音量条压住。
            if (rawVolY >= 0f) {
                candidate = Math.min(candidate, rawVolY);
            } else {
                candidate = Math.min(candidate, rawVolY - Math.abs(offset));
            }
            aboveVisible.get(slot).setTranslationY(candidate);
        }
    }

    // ------------------------------------------------------------ 内部辅助

    private static void ensureSettingsListener(Context context) {
        if (settingsAttached || context == null) {
            return;
        }
        settingsAttached = true;
        HyperVolumeDeckSettings.attach(context, () -> MAIN.post(() -> {
            reapplyCurrentLayout();
            refreshCustomPanelPosition();
        }));
    }

    private static ViewGroup ensureTopContainer(ViewGroup dialog) {
        if (!needShowDialog(dialog)) {
            return null;
        }
        View existing = dialog.findViewWithTag(TOP_BUTTONS_TAG);
        if (existing instanceof ViewGroup group) {
            topButtonsLayoutRef = new WeakReference<>(group);
            return group;
        }
        LinearLayout top = new LinearLayout(dialog.getContext());
        top.setTag(TOP_BUTTONS_TAG);
        top.setId(View.generateViewId());
        top.setOrientation(LinearLayout.VERTICAL);
        top.setGravity(Gravity.END);
        top.setClipChildren(false);
        top.setClipToPadding(false);
        top.setVisibility(View.GONE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dialog.addView(top, 0, params);
        topButtonsLayoutRef = new WeakReference<>(top);
        return top;
    }

    private static boolean syncButtonContainer(
            ViewGroup container, List<View> orderedButtons, int gap, View trailingDivider) {
        List<View> desired = new ArrayList<>(orderedButtons.size() + 1);
        for (View btn : orderedButtons) {
            if (btn != null) {
                desired.add(btn);
            }
        }
        if (trailingDivider != null) {
            desired.add(trailingDivider);
        }

        for (int targetIndex = 0; targetIndex < desired.size(); targetIndex++) {
            View child = desired.get(targetIndex);
            if (child.getParent() != container) {
                reparent(child, container, Math.min(targetIndex, container.getChildCount()));
            } else if (container.indexOfChild(child) != targetIndex) {
                container.removeView(child);
                container.addView(child, Math.min(targetIndex, container.getChildCount()));
            }
        }

        boolean firstVisible = true;
        boolean anyVisible = false;
        for (View btn : orderedButtons) {
            if (btn == null || btn.getVisibility() != View.VISIBLE) {
                continue;
            }
            anyVisible = true;
            setTopMargin(btn, firstVisible ? 0 : gap);
            firstVisible = false;
        }
        return anyVisible;
    }

    private static void syncShowHideAnimator() {
        Object animator = showHideAnimatorRef.get();
        View volumeView = showHideAnimatorViewRef.get();
        if (animator == null || volumeView == null || volumeView != dialogViewRef.get()) {
            return;
        }
        List<View> allButtons = collectAllOrderedButtons();
        if (allButtons.isEmpty()) {
            return;
        }
        View[] targetArray = allButtons.toArray(new View[0]);
        if (!setButtonArray(animator, volumeView, "mRingerBtnLayouts", targetArray)) {
            setButtonArray(animator, volumeView, "ringerBtnLayouts", targetArray);
        }
    }

    private static boolean setButtonArray(
            Object animator, View volumeView, String rowsFieldName, View[] targetArray) {
        try {
            Field rowsField = animator.getClass().getDeclaredField(rowsFieldName);
            rowsField.setAccessible(true);
            View[] current = (View[]) rowsField.get(animator);
            if (Arrays.equals(current, targetArray)) {
                return true;
            }
            rowsField.set(animator, targetArray);

            Field positionsField = animator.getClass().getDeclaredField("ringerBtnLayoutsX");
            positionsField.setAccessible(true);
            Float[] positions = new Float[targetArray.length];
            for (int index = 0; index < targetArray.length; index++) {
                positions[index] = targetArray[index].getX() + volumeView.getX();
            }
            positionsField.set(animator, positions);

            try {
                Field scalesField = animator.getClass().getDeclaredField("ringerBtnLayoutsScale");
                scalesField.setAccessible(true);
                Float[] scales = new Float[targetArray.length];
                Arrays.fill(scales, 1.0f);
                scalesField.set(animator, scales);
            } catch (NoSuchFieldException ignored) {
                // 非 RT 版本没有这个字段。
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static List<View> collectAllOrderedButtons() {
        View silent = silentRowRef.get();
        View dnd = dndRowRef.get();
        View anc = ancRowRef.get();
        View appVol = appVolumeRowRef.get();
        List<View> result = new ArrayList<>(4);
        for (String id : HyperVolumeDeckSettings.componentOrder()) {
            if (HyperVolumeDeckSettings.COMPONENT_VOLUME.equals(id)) {
                continue;
            }
            View btn = buttonForId(id, silent, dnd, anc, appVol);
            if (btn != null) {
                result.add(btn);
            }
        }
        return result;
    }

    private static void reparent(View child, ViewGroup target, int index) {
        if (child.getParent() instanceof ViewGroup oldParent) {
            oldParent.removeView(child);
        }
        child.setTranslationX(0f);
        child.setTranslationY(0f);
        if (child.getLayoutParams() == null) {
            target.addView(child, index, defaultChildParams());
        } else {
            target.addView(child, index);
        }
    }

    private static LinearLayout.LayoutParams defaultChildParams() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static View buttonForId(String id, View silent, View dnd, View anc, View appVol) {
        return switch (id) {
            case HyperVolumeDeckSettings.COMPONENT_SILENT -> silent;
            case HyperVolumeDeckSettings.COMPONENT_DND -> dnd;
            case HyperVolumeDeckSettings.COMPONENT_ANC -> anc;
            case HyperVolumeDeckSettings.COMPONENT_APP_VOLUME -> appVol;
            default -> null;
        };
    }

    private static int measureCollapsedTotalHeight(Context context) {
        int btnHeight = dimension(context, "o3_miui_ringer_btn_height", 40);
        int gap = collapsedGap(context);

        int barHeight = 0;
        ViewGroup volumeContainer = volumeContainerRef.get();
        if (volumeContainer != null && volumeContainer.getHeight() > 0) {
            barHeight = volumeContainer.getHeight();
        }
        if (barHeight <= 0) {
            int nativeDefaultTotal = dimension(context, "o3_miui_volume_background_height", 272);
            barHeight = Math.max(dp(context, 140), nativeDefaultTotal - 2 * (btnHeight + gap));
        }

        int visibleCount = 0;
        for (View btn : collectAllOrderedButtons()) {
            if (btn.getVisibility() == View.VISIBLE) {
                visibleCount++;
            }
        }
        return barHeight + visibleCount * (btnHeight + gap);
    }

    private static int[] resolveSafeVerticalInsets(Context context, boolean landscape) {
        ViewGroup dialog = dialogViewRef.get();
        if (dialog != null) {
            WindowInsets rootInsets = dialog.getRootWindowInsets();
            if (rootInsets != null) {
                Insets insets = rootInsets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                int extra = dp(context, landscape ? 8 : 12);
                int top = Math.max(extra, insets.top + extra);
                int bottom = Math.max(extra, insets.bottom + extra);
                return new int[]{top, bottom};
            }
        }
        int extra = dp(context, 12);
        if (landscape) {
            return new int[]{extra, extra};
        }
        int statusBar = systemDimen(context, "status_bar_height", 36);
        int navBar = systemDimen(context, "navigation_bar_height", 24);
        return new int[]{statusBar + extra, navBar + extra};
    }

    private static int systemDimen(Context context, String name, int fallbackDp) {
        int id = context.getResources().getIdentifier(name, "dimen", "android");
        return id == 0 ? dp(context, fallbackDp)
                : context.getResources().getDimensionPixelSize(id);
    }

    private static int collapsedGap(Context context) {
        return dimension(context, "miui_volume_footer_margin_top", 10);
    }

    private static int expandedGap(Context context, boolean needShowDialog) {
        return needShowDialog
                ? dimension(context, "o3_miui_volume_ringer_divider_height", 14)
                : dimension(context, "o3_miui_volume_ringer_divider_height_cc", 16);
    }

    private static boolean needShowDialog(View view) {
        Object value = readField(view, "mNeedShowDialog");
        return !(value instanceof Boolean show) || show;
    }

    private static boolean isExpanded(View view, boolean fallback) {
        try {
            Method method = view.getClass().getMethod("isExpanded");
            Object value = method.invoke(view);
            if (value instanceof Boolean expanded) {
                return expanded;
            }
        } catch (Throwable ignored) {
            // 部分视图没有公开该方法。
        }
        return fallback;
    }

    private static boolean isExpandCollapsedAnimating(View view) {
        try {
            Method method = view.getClass().getMethod("isExpandCollapsedAnimating");
            Object value = method.invoke(view);
            return Boolean.TRUE.equals(value);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void setTopMargin(View view, int marginTop) {
        if (view != null && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params
                && params.topMargin != marginTop) {
            params.topMargin = marginTop;
            view.setLayoutParams(params);
        }
    }

    private static void setBottomMargin(View view, int marginBottom) {
        if (view != null && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams params
                && params.bottomMargin != marginBottom) {
            params.bottomMargin = marginBottom;
            view.setLayoutParams(params);
        }
    }

    static void setWrapContentHeight(View view) {
        if (view == null) {
            return;
        }
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null && params.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            view.setLayoutParams(params);
        }
    }

    private static Object readField(Object target, String name) {
        for (Class<?> type = target.getClass(); type != null && type != Object.class;
                type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (Throwable ignored) {
                // 继续向父类查找。
            }
        }
        return null;
    }

    private static View find(View root, String name) {
        if (root == null) {
            return null;
        }
        int id = resource(root.getContext(), "id", name);
        return id == 0 ? null : root.findViewById(id);
    }

    private static int resource(Context context, String type, String name) {
        Resources resources = context.getResources();
        int id = resources.getIdentifier(name, type, PLUGIN_PACKAGE);
        if (id == 0) {
            id = resources.getIdentifier(name, type, context.getPackageName());
        }
        return id;
    }

    private static int dimension(Context context, String name, int fallbackDp) {
        int id = resource(context, "dimen", name);
        return id == 0 ? dp(context, fallbackDp)
                : context.getResources().getDimensionPixelSize(id);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}