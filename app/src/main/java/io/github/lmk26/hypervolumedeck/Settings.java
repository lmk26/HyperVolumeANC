package io.github.lmk26.hypervolumedeck;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Module options. The values live in this app and are published to the scoped
 * processes through {@link ModuleConfigProvider} and a change broadcast.
 */
final class Settings {
    static final String PREFS_NAME = "hypervolumedeck_settings";
    static final String KEY_MODULE_ENABLED = "module_enabled";
    static final String KEY_CYCLE_INCLUDE_OFF = "cycle_include_off";
    static final String KEY_ISLAND_NOTIFICATION = "island_notification";
    static final String KEY_APP_VOLUME_ENTRY = "app_volume_entry";
    static final String KEY_COMPONENT_ORDER = "component_order";
    static final String KEY_PANEL_VERTICAL_POSITION = "panel_vertical_position";
    static final String KEY_PANEL_TIMEOUT_SECONDS = "panel_timeout_seconds";
    static final String KEY_LANGUAGE = "app_language";
    static final String KEY_THEME_MODE = "theme_mode";

    static final String COMPONENT_APP_VOLUME = "app_volume";
    static final String COMPONENT_VOLUME = "volume";
    static final String COMPONENT_SILENT = "silent";
    static final String COMPONENT_DND = "dnd";
    static final String COMPONENT_ANC = "anc";

    static final List<String> DEFAULT_COMPONENTS = Collections.unmodifiableList(Arrays.asList(
            COMPONENT_APP_VOLUME,
            COMPONENT_VOLUME,
            COMPONENT_SILENT,
            COMPONENT_DND,
            COMPONENT_ANC
    ));
    static final String DEFAULT_COMPONENT_ORDER = String.join(",", DEFAULT_COMPONENTS);
    static final int MIN_PANEL_VERTICAL_POSITION = 0;
    static final int MAX_PANEL_VERTICAL_POSITION = 100;
    // 未自定义时保持为 -1，不在系统界面内挂接垂直位置钩子。
    static final int PANEL_VERTICAL_POSITION_DEFAULT = -1;
    static final int DEFAULT_PANEL_VERTICAL_SLIDER = 50;
    static final int MIN_PANEL_TIMEOUT_SECONDS = 1;
    static final int MAX_PANEL_TIMEOUT_SECONDS = 10;
    // 未自定义时保持为 -1，不在系统界面内挂接自动消失时间钩子。
    static final int PANEL_TIMEOUT_SECONDS_DEFAULT = -1;
    static final int DEFAULT_PANEL_TIMEOUT_SLIDER = 3;

    /** 桌面图标的启动入口，隐藏开关只切换这个别名，模块设置入口仍在 MainActivity 上。 */
    private static final String LAUNCHER_ALIAS = ".LauncherActivity";

    static final String LANGUAGE_SYSTEM = "system";
    static final String LANGUAGE_ZH = "zh";
    static final String LANGUAGE_EN = "en";

    static final String THEME_SYSTEM = "system";
    static final String THEME_LIGHT = "light";
    static final String THEME_DARK = "dark";

    private static final String[] TARGETS = {
            "com.android.systemui",
            "com.xiaomi.bluetooth",
            "com.miui.misound",
    };

    private Settings() {
    }

    static boolean moduleEnabled(Context context) {
        return preferences(context).getBoolean(KEY_MODULE_ENABLED, true);
    }

    static boolean cycleIncludesOff(Context context) {
        return preferences(context).getBoolean(KEY_CYCLE_INCLUDE_OFF, false);
    }

    /** 切到降噪 / 通透时是否用超级岛提示，默认开启。 */
    static boolean islandNotification(Context context) {
        return preferences(context).getBoolean(KEY_ISLAND_NOTIFICATION, true);
    }

    /** 音量条上的分应用音量入口（小米声音提供面板）是否启用，默认开启。 */
    static boolean appVolumeEntry(Context context) {
        return preferences(context).getBoolean(KEY_APP_VOLUME_ENTRY, true);
    }

    static List<String> getComponentOrderList(Context context) {
        String raw = preferences(context).getString(KEY_COMPONENT_ORDER, DEFAULT_COMPONENT_ORDER);
        return normalizeOrderList(raw);
    }

    static String getComponentOrder(Context context) {
        return String.join(",", getComponentOrderList(context));
    }

    static int getPanelVerticalPosition(Context context) {
        int value = preferences(context).getInt(
                KEY_PANEL_VERTICAL_POSITION, PANEL_VERTICAL_POSITION_DEFAULT);
        if (value < MIN_PANEL_VERTICAL_POSITION) {
            return PANEL_VERTICAL_POSITION_DEFAULT;
        }
        return clamp(value, MIN_PANEL_VERTICAL_POSITION, MAX_PANEL_VERTICAL_POSITION);
    }

    static boolean hasCustomPanelVerticalPosition(Context context) {
        return getPanelVerticalPosition(context) >= MIN_PANEL_VERTICAL_POSITION;
    }

    static int getPanelTimeoutSeconds(Context context) {
        int value = preferences(context).getInt(
                KEY_PANEL_TIMEOUT_SECONDS, PANEL_TIMEOUT_SECONDS_DEFAULT);
        if (value < MIN_PANEL_TIMEOUT_SECONDS) {
            return PANEL_TIMEOUT_SECONDS_DEFAULT;
        }
        return clamp(value, MIN_PANEL_TIMEOUT_SECONDS, MAX_PANEL_TIMEOUT_SECONDS);
    }

    static boolean hasCustomPanelTimeout(Context context) {
        return getPanelTimeoutSeconds(context) >= MIN_PANEL_TIMEOUT_SECONDS;
    }

    static void setModuleEnabled(Context context, boolean value) {
        writeBoolean(context, KEY_MODULE_ENABLED, value);
    }

    static void setCycleIncludesOff(Context context, boolean value) {
        writeBoolean(context, KEY_CYCLE_INCLUDE_OFF, value);
    }

    static void setIslandNotification(Context context, boolean value) {
        writeBoolean(context, KEY_ISLAND_NOTIFICATION, value);
    }

    static void setAppVolumeEntry(Context context, boolean value) {
        writeBoolean(context, KEY_APP_VOLUME_ENTRY, value);
    }

    static void setComponentOrder(Context context, List<String> order) {
        String joined = String.join(",", normalizeOrderList(order));
        preferences(context).edit().putString(KEY_COMPONENT_ORDER, joined).apply();
        notifyScopes(context);
    }

    static void setPanelVerticalPosition(Context context, int value) {
        int clamped = clamp(value, MIN_PANEL_VERTICAL_POSITION, MAX_PANEL_VERTICAL_POSITION);
        preferences(context).edit().putInt(KEY_PANEL_VERTICAL_POSITION, clamped).apply();
        notifyScopes(context);
    }

    static void resetPanelVerticalPosition(Context context) {
        preferences(context).edit().remove(KEY_PANEL_VERTICAL_POSITION).apply();
        notifyScopes(context);
    }

    static void setPanelTimeoutSeconds(Context context, int value) {
        int clamped = clamp(value, MIN_PANEL_TIMEOUT_SECONDS, MAX_PANEL_TIMEOUT_SECONDS);
        preferences(context).edit().putInt(KEY_PANEL_TIMEOUT_SECONDS, clamped).apply();
        notifyScopes(context);
    }

    static void resetPanelTimeoutSeconds(Context context) {
        preferences(context).edit().remove(KEY_PANEL_TIMEOUT_SECONDS).apply();
        notifyScopes(context);
    }

    /**
     * 桌面图标是否已隐藏。状态由系统包管理器保管，所以这里直接读组件状态而不是偏好设置，
     * 清除应用数据或从模块管理器进来时都能拿到真实值。
     */
    static boolean launcherIconHidden(Context context) {
        try {
            int state = context.getPackageManager().getComponentEnabledSetting(
                    launcherAlias(context));
            return state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
        } catch (Throwable error) {
            return false;
        }
    }

    static void setLauncherIconHidden(Context context, boolean hidden) {
        try {
            context.getPackageManager().setComponentEnabledSetting(
                    launcherAlias(context),
                    hidden
                            ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Throwable ignored) {
            // 没有权限或被系统拒绝时保持原样，开关会在下次刷新时回到真实状态。
        }
    }

    private static ComponentName launcherAlias(Context context) {
        return new ComponentName(context.getPackageName(),
                context.getPackageName() + LAUNCHER_ALIAS);
    }

    static String getLanguage(Context context) {
        return preferences(context).getString(KEY_LANGUAGE, LANGUAGE_SYSTEM);
    }

    static void setLanguage(Context context, String value) {
        preferences(context).edit().putString(KEY_LANGUAGE, value).apply();
    }

    static String getThemeMode(Context context) {
        return preferences(context).getString(KEY_THEME_MODE, THEME_SYSTEM);
    }

    static void setThemeMode(Context context, String value) {
        preferences(context).edit().putString(KEY_THEME_MODE, value).apply();
    }

    static List<String> normalizeOrderList(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>(DEFAULT_COMPONENTS);
        }
        return normalizeOrderList(Arrays.asList(raw.split(",")));
    }

    static List<String> normalizeOrderList(List<String> items) {
        Set<String> valid = new LinkedHashSet<>();
        if (items != null) {
            for (String item : items) {
                if (item == null) {
                    continue;
                }
                String trimmed = item.trim();
                if (DEFAULT_COMPONENTS.contains(trimmed)) {
                    valid.add(trimmed);
                }
            }
        }
        for (String fallback : DEFAULT_COMPONENTS) {
            valid.add(fallback);
        }
        return new ArrayList<>(valid);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static void writeBoolean(Context context, String key, boolean value) {
        preferences(context).edit().putBoolean(key, value).apply();
        notifyScopes(context);
    }

    /** Tells the hooked processes to pick the new options up without a restart. */
    static void notifyScopes(Context context) {
        Context appContext = context.getApplicationContext();
        for (String target : TARGETS) {
            try {
                appContext.sendBroadcast(new Intent(ModuleConfigProvider.ACTION_CONFIG_CHANGED)
                        .setPackage(target)
                        .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        .putExtra(ModuleConfigProvider.EXTRA_MODULE_ENABLED,
                                moduleEnabled(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_CYCLE_INCLUDE_OFF,
                                cycleIncludesOff(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_ISLAND_NOTIFICATION,
                                islandNotification(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_APP_VOLUME_ENTRY,
                                appVolumeEntry(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_COMPONENT_ORDER,
                                getComponentOrder(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_PANEL_VERTICAL_POSITION,
                                getPanelVerticalPosition(appContext))
                        .putExtra(ModuleConfigProvider.EXTRA_PANEL_TIMEOUT_SECONDS,
                                getPanelTimeoutSeconds(appContext)));
            } catch (Throwable ignored) {
                // The target may not be running; it reads the provider on start instead.
            }
        }
    }
}