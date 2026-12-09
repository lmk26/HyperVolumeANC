package io.github.lmk26.hypervolumedeck.hook;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Module options published by the settings app. Values are read once from the
 * module provider and kept in sync through its change broadcast.
 */
final class HyperVolumeDeckSettings {
    static final String ACTION_CONFIG_CHANGED =
            "io.github.lmk26.hypervolumedeck.action.CONFIG_CHANGED";
    static final String EXTRA_MODULE_ENABLED = "module_enabled";
    static final String EXTRA_CYCLE_INCLUDE_OFF = "cycle_include_off";
    static final String EXTRA_ISLAND_NOTIFICATION = "island_notification";
    static final String EXTRA_APP_VOLUME_ENTRY = "app_volume_entry";
    static final String EXTRA_COMPONENT_ORDER = "component_order";
    static final String EXTRA_PANEL_VERTICAL_POSITION = "panel_vertical_position";
    static final String EXTRA_PANEL_TIMEOUT_SECONDS = "panel_timeout_seconds";

    static final String COMPONENT_APP_VOLUME = "app_volume";
    static final String COMPONENT_VOLUME = "volume";
    static final String COMPONENT_SILENT = "silent";
    static final String COMPONENT_DND = "dnd";
    static final String COMPONENT_ANC = "anc";

    private static final List<String> DEFAULT_COMPONENTS = Collections.unmodifiableList(
            Arrays.asList(
                    COMPONENT_APP_VOLUME,
                    COMPONENT_VOLUME,
                    COMPONENT_SILENT,
                    COMPONENT_DND,
                    COMPONENT_ANC
            ));

    static final int UNSET_VERTICAL_POSITION = -1;
    static final int UNSET_TIMEOUT_SECONDS = -1;

    private static final Uri CONFIG_URI = Uri.parse(
            "content://io.github.lmk26.hypervolumedeck.config");
    private static final String METHOD_GET = "get";

    private static volatile Context appContext;
    private static final CopyOnWriteArrayList<Runnable> changeListeners =
            new CopyOnWriteArrayList<>();
    private static volatile boolean observing;
    private static volatile boolean loadStarted;
    private static volatile boolean loaded;
    private static volatile boolean moduleEnabled = true;
    private static volatile boolean cycleIncludeOff;
    private static volatile boolean islandNotification = true;
    private static volatile boolean appVolumeEntry = true;
    private static volatile List<String> componentOrder = DEFAULT_COMPONENTS;
    private static volatile int panelVerticalPosition = UNSET_VERTICAL_POSITION;
    private static volatile int panelTimeoutSeconds = UNSET_TIMEOUT_SECONDS;

    private HyperVolumeDeckSettings() {
    }

    static void attach(Context context, Runnable onChanged) {
        if (context != null && appContext == null) {
            Context application = context.getApplicationContext();
            appContext = application == null ? context : application;
        }
        if (onChanged != null) {
            changeListeners.addIfAbsent(onChanged);
        }
        registerReceiver();
        if (!loadStarted && appContext != null) {
            loadStarted = true;
            Thread loader = new Thread(HyperVolumeDeckSettings::load, "hypervolumedeck-options");
            loader.setDaemon(true);
            loader.start();
        }
    }

    static void addListener(Runnable listener) {
        if (listener != null) {
            changeListeners.addIfAbsent(listener);
        }
    }

    static boolean moduleEnabled() {
        return moduleEnabled;
    }

    static boolean cycleIncludesOff() {
        return cycleIncludeOff;
    }

    /** 切换降噪 / 通透时是否显示超级岛提示。 */
    static boolean islandNotification() {
        return islandNotification;
    }

    /** 是否在音量面板显示分应用音量入口（有应用发声时才出现）。 */
    static boolean appVolumeEntryEnabled() {
        return appVolumeEntry;
    }

    static List<String> componentOrder() {
        return componentOrder;
    }

    static boolean hasCustomPanelVerticalPosition() {
        return panelVerticalPosition >= 0;
    }

    static int panelVerticalPosition() {
        return panelVerticalPosition;
    }

    static boolean hasCustomPanelTimeout() {
        return panelTimeoutSeconds >= 1;
    }

    static int panelTimeoutSeconds() {
        return panelTimeoutSeconds;
    }

    private static void registerReceiver() {
        if (observing) {
            return;
        }
        Context context = appContext;
        if (context == null) {
            return;
        }
        try {
            context.registerReceiver(new BroadcastReceiver() {
                @Override
                public void onReceive(Context receiverContext, Intent intent) {
                    if (!ACTION_CONFIG_CHANGED.equals(intent == null ? null : intent.getAction())) {
                        return;
                    }
                    moduleEnabled = intent.getBooleanExtra(EXTRA_MODULE_ENABLED, moduleEnabled);
                    cycleIncludeOff = intent.getBooleanExtra(
                            EXTRA_CYCLE_INCLUDE_OFF, cycleIncludeOff);
                    islandNotification = intent.getBooleanExtra(
                            EXTRA_ISLAND_NOTIFICATION, islandNotification);
                    appVolumeEntry = intent.getBooleanExtra(
                            EXTRA_APP_VOLUME_ENTRY, appVolumeEntry);
                    if (intent.hasExtra(EXTRA_COMPONENT_ORDER)) {
                        componentOrder = normalizeOrder(
                                intent.getStringExtra(EXTRA_COMPONENT_ORDER));
                    }
                    if (intent.hasExtra(EXTRA_PANEL_VERTICAL_POSITION)) {
                        panelVerticalPosition = normalizeVerticalPosition(intent.getIntExtra(
                                EXTRA_PANEL_VERTICAL_POSITION, panelVerticalPosition));
                    }
                    if (intent.hasExtra(EXTRA_PANEL_TIMEOUT_SECONDS)) {
                        panelTimeoutSeconds = normalizeTimeoutSeconds(intent.getIntExtra(
                                EXTRA_PANEL_TIMEOUT_SECONDS, panelTimeoutSeconds));
                    }
                    loaded = true;
                    HookLog.i("module options changed enabled=" + moduleEnabled
                            + " includeOff=" + cycleIncludeOff
                            + " island=" + islandNotification
                            + " appVolume=" + appVolumeEntry
                            + " order=" + componentOrder
                            + " pos=" + panelVerticalPosition
                            + " timeout=" + panelTimeoutSeconds);
                    notifyChanged();
                }
            }, new IntentFilter(ACTION_CONFIG_CHANGED), Context.RECEIVER_EXPORTED);
            observing = true;
        } catch (Throwable error) {
            HookLog.w("failed to observe module options", error);
        }
    }

    private static void load() {
        Context context = appContext;
        if (context == null) {
            return;
        }
        boolean hadValues = loaded;
        boolean previousEnabled = moduleEnabled;
        boolean previousIncludeOff = cycleIncludeOff;
        boolean previousIsland = islandNotification;
        boolean previousAppVolume = appVolumeEntry;
        List<String> previousOrder = componentOrder;
        int previousPos = panelVerticalPosition;
        int previousTimeout = panelTimeoutSeconds;
        try {
            Bundle result = context.getContentResolver().call(CONFIG_URI, METHOD_GET, null, null);
            if (result == null) {
                return;
            }
            moduleEnabled = result.getBoolean(EXTRA_MODULE_ENABLED, true);
            cycleIncludeOff = result.getBoolean(EXTRA_CYCLE_INCLUDE_OFF, false);
            islandNotification = result.getBoolean(EXTRA_ISLAND_NOTIFICATION, true);
            appVolumeEntry = result.getBoolean(EXTRA_APP_VOLUME_ENTRY, true);
            componentOrder = normalizeOrder(result.getString(EXTRA_COMPONENT_ORDER));
            panelVerticalPosition = normalizeVerticalPosition(
                    result.getInt(EXTRA_PANEL_VERTICAL_POSITION, UNSET_VERTICAL_POSITION));
            panelTimeoutSeconds = normalizeTimeoutSeconds(
                    result.getInt(EXTRA_PANEL_TIMEOUT_SECONDS, UNSET_TIMEOUT_SECONDS));
            loaded = true;
            HookLog.i("module options loaded enabled=" + moduleEnabled
                    + " includeOff=" + cycleIncludeOff
                    + " island=" + islandNotification
                    + " appVolume=" + appVolumeEntry
                    + " order=" + componentOrder
                    + " pos=" + panelVerticalPosition
                    + " timeout=" + panelTimeoutSeconds);
        } catch (Throwable error) {
            HookLog.w("failed to read module options", error);
            return;
        }
        if (!hadValues
                || previousEnabled != moduleEnabled
                || previousIncludeOff != cycleIncludeOff
                || previousIsland != islandNotification
                || previousAppVolume != appVolumeEntry
                || !previousOrder.equals(componentOrder)
                || previousPos != panelVerticalPosition
                || previousTimeout != panelTimeoutSeconds) {
            notifyChanged();
        }
    }

    private static List<String> normalizeOrder(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_COMPONENTS;
        }
        Set<String> valid = new LinkedHashSet<>();
        for (String item : raw.split(",")) {
            String trimmed = item.trim();
            if (DEFAULT_COMPONENTS.contains(trimmed)) {
                valid.add(trimmed);
            }
        }
        for (String fallback : DEFAULT_COMPONENTS) {
            valid.add(fallback);
        }
        return Collections.unmodifiableList(new ArrayList<>(valid));
    }

    private static int normalizeVerticalPosition(int value) {
        return value < 0 ? UNSET_VERTICAL_POSITION : clamp(value, 0, 100);
    }

    private static int normalizeTimeoutSeconds(int value) {
        return value < 1 ? UNSET_TIMEOUT_SECONDS : clamp(value, 1, 10);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void notifyChanged() {
        for (Runnable listener : changeListeners) {
            try {
                listener.run();
            } catch (Throwable error) {
                HookLog.w("options listener failed", error);
            }
        }
    }
}