package io.github.lmk26.hypervolumedeck;

import android.app.LocaleManager;
import android.content.Context;
import android.os.LocaleList;

/**
 * Applies the stored per-app language through the platform so activities receive
 * resources for the chosen locale.
 */
final class LocaleHelper {
    private LocaleHelper() {
    }

    static void applyStored(Context context) {
        LocaleManager manager = context.getSystemService(LocaleManager.class);
        if (manager == null) {
            return;
        }
        LocaleList target = switch (Settings.getLanguage(context)) {
            case Settings.LANGUAGE_ZH -> LocaleList.forLanguageTags("zh-CN");
            case Settings.LANGUAGE_EN -> LocaleList.forLanguageTags("en");
            default -> LocaleList.getEmptyLocaleList();
        };
        try {
            if (!target.equals(manager.getApplicationLocales())) {
                manager.setApplicationLocales(target);
            }
        } catch (Throwable ignored) {
            // Older builds without per-app language support simply keep the system locale.
        }
    }
}
