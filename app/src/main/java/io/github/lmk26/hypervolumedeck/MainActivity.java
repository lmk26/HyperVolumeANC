package io.github.lmk26.hypervolumedeck;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 单页设置主页：模块状态、面板组件、模块和应用设置、支持的耳机与关于。 */
public final class MainActivity extends Activity {
    private static final String STATE_SCROLL_Y = "scroll_y";

    private static final String UPSTREAM_PROJECT_URL = "https://github.com/zhhhyyyyyy/HyperVolumeANC";
    private static final String HUAWEI_PODS_URL = "https://github.com/Nshpiter/HuaweiPods";
    private static final String SONY_PODS_URL = "https://github.com/Mercury000/SonyPods";
    private static final String OPPO_PODS_URL = "https://github.com/1812z/OppoPods";
    private static final String OPPO_PODS_UPSTREAM_URL = "https://github.com/Leaf-lsgtky/OppoPods";

    private static final String[] LANGUAGE_VALUES = {
            Settings.LANGUAGE_SYSTEM, Settings.LANGUAGE_ZH, Settings.LANGUAGE_EN};
    private static final String[] THEME_VALUES = {
            Settings.THEME_SYSTEM, Settings.THEME_LIGHT, Settings.THEME_DARK};

    private final Map<String, String> scopes = new LinkedHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private ScrollView mainScrollView;
    private View topDividerView;
    private LinearLayout appSettingsCard;
    private int pendingScrollY;

    private View statusDot;
    private TextView statusSummary;
    private TextView statusDetail;

    private Switch appVolumeSwitch;
    private Switch moduleSwitch;
    private SortableComponentList componentList;

    private SeekBar verticalSeekBar;
    private TextView verticalValueView;
    private ImageView verticalResetButton;
    private SeekBar timeoutSeekBar;
    private TextView timeoutValueView;
    private ImageView timeoutResetButton;

    private Switch cycleSwitch;
    private Switch islandSwitch;
    private Switch hideIconSwitch;
    private LinearLayout modeStrip;

    private TextView languageSummary;
    private TextView themeSummary;

    private boolean binding;
    private boolean probing;
    private boolean trackingVertical;
    private boolean trackingTimeout;

    private final BroadcastReceiver statusReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && HookStatus.ACTION_PONG.equals(intent.getAction())) {
                HookStatus.acceptAnswer(MainActivity.this, intent);
            }
            refreshStatusCard();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ThemeHelper.applyStored(this);
        LocaleHelper.applyStored(this);
        pendingScrollY = savedInstanceState != null
                ? Math.max(0, savedInstanceState.getInt(STATE_SCROLL_Y, 0))
                : 0;
        renderHome(null);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int scrollY = mainScrollView.getScrollY();
        // 语言切换可能改变前面卡片的高度，应用设置可见时以该卡片为滚动锚点。
        Integer appSettingsOffset = appSettingsCard.getHeight() > 0
                && scrollY < appSettingsCard.getBottom()
                && scrollY + mainScrollView.getHeight() > appSettingsCard.getTop()
                ? scrollY - appSettingsCard.getTop() : null;
        if (scrollY > 0) {
            pendingScrollY = scrollY;
        }
        getTheme().rebase();
        renderHome(appSettingsOffset);
    }

    private void renderHome(Integer appSettingsOffset) {
        scopes.put(HookStatus.SYSTEM_UI, getString(R.string.settings_scope_systemui));
        scopes.put(HookStatus.BLUETOOTH_EXTENSION, getString(R.string.settings_scope_bluetooth));
        scopes.put(HookStatus.MISOUND, getString(R.string.settings_scope_misound));
        trackingVertical = false;
        trackingTimeout = false;
        setContentView(buildContentView(appSettingsOffset));
        getWindow().setBackgroundDrawableResource(R.color.window_background);
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            boolean dark = (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            controller.setSystemBarsAppearance(dark ? 0 : lightBars, lightBars);
        }
        refreshState();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        int currentY = mainScrollView != null ? mainScrollView.getScrollY() : 0;
        // 若系统重建时首页尚未完成首次布局，保留待恢复的滚动位置。
        outState.putInt(STATE_SCROLL_Y, currentY > 0 ? currentY : pendingScrollY);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Settings.notifyScopes(this);
        registerReceiver(statusReceiver,
                new IntentFilter(HookStatus.ACTION_PONG), Context.RECEIVER_EXPORTED);
        probeStatus();
        refreshState();
    }

    @Override
    protected void onPause() {
        try {
            unregisterReceiver(statusReceiver);
        } catch (Throwable ignored) {
            // 未注册时忽略。
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private View buildContentView(Integer appSettingsOffset) {
        LinearLayout root = Ui.screen(this);

        View restartButton = Ui.iconButton(this, R.drawable.ic_restart,
                R.string.restart_dialog_title,
                view -> RestartScopeDialog.show(this, scopes,
                        targets -> ScopeRestarter.restart(this, targets)));
        LinearLayout topBar = Ui.topBar(this, getString(R.string.app_name), restartButton);
        topBar.setBackgroundColor(getColor(R.color.window_background));
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View topDivider = new View(this);
        topDivider.setBackgroundColor(getColor(R.color.divider_color));
        topDivider.setAlpha(0f);
        topDividerView = topDivider;
        root.addView(topDivider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 0.5f))));

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setClipToPadding(false);
        mainScrollView = scrollView;
        scrollView.setOnScrollChangeListener((view, scrollX, scrollY, oldX, oldY) ->
                updateTopDivider(scrollY));

        int side = Ui.dp(this, 16);
        int bottomBase = Ui.dp(this, 28);
        LinearLayout content = Ui.column(this);
        content.setPadding(side, Ui.dp(this, 4), side, bottomBase);

        addStatusSection(content);
        addComponentsSection(content, scrollView);
        addVolumePanelSection(content);
        addModuleSettingsSection(content);
        addAppSettingsSection(content);
        addDevicesSection(content);
        addAboutSection(content);

        scrollView.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f));

        if (pendingScrollY > 0 || appSettingsOffset != null) {
            scrollView.getViewTreeObserver().addOnGlobalLayoutListener(
                    new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            if (content.getHeight() <= 0 || scrollView.getHeight() <= 0) {
                                return;
                            }
                            scrollView.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            int restoreY = appSettingsOffset == null
                                    ? pendingScrollY : appSettingsCard.getTop() + appSettingsOffset;
                            scrollView.scrollTo(0, Math.max(0, restoreY));
                            updateTopDivider(scrollView.getScrollY());
                            pendingScrollY = 0;
                        }
                    });
        }

        Ui.applySystemBarInsets(root, topBar, content, topBar.getPaddingTop(), bottomBase);
        return root;
    }

    private void updateTopDivider(int scrollY) {
        if (topDividerView == null) {
            return;
        }
        float fadeDistance = Math.max(1, Ui.dp(this, 16));
        topDividerView.setAlpha(Math.min(1f, Math.max(0f, scrollY / fadeDistance)));
    }

    private void addStatusSection(LinearLayout content) {
        TextView title = Ui.groupTitle(this, getString(R.string.settings_group_status));
        title.setPadding(title.getPaddingLeft(), Ui.dp(this, 6),
                title.getPaddingRight(), Ui.dp(this, 8));
        content.addView(title);

        LinearLayout card = Ui.card(this);
        LinearLayout clickable = Ui.column(this);
        clickable.setBackground(getDrawable(R.drawable.bg_row));
        clickable.setClickable(true);
        clickable.setFocusable(true);
        clickable.setOnClickListener(view -> DiagnosticsActivity.start(this));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 12));

        statusDot = Ui.statusDot(this);
        LinearLayout.LayoutParams dotParams =
                new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10));
        dotParams.rightMargin = Ui.dp(this, 12);
        header.addView(statusDot, dotParams);

        LinearLayout labels = Ui.column(this);
        labels.addView(Ui.text(this, getString(R.string.settings_status_title), 16,
                R.color.text_primary, true));
        statusSummary = Ui.text(this, "", 13, R.color.text_secondary, false);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = Ui.dp(this, 2);
        labels.addView(statusSummary, summaryParams);
        header.addView(labels, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        TextView actionLabel = Ui.text(this, getString(R.string.settings_status_open), 13,
                R.color.text_secondary, false);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionParams.rightMargin = Ui.dp(this, 4);
        header.addView(actionLabel, actionParams);
        header.addView(Ui.chevron(this));
        clickable.addView(header);

        Ui.addDivider(clickable);

        statusDetail = Ui.text(this, "", 12, R.color.text_secondary, false);
        statusDetail.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 12));
        clickable.addView(statusDetail);

        card.addView(clickable);
        Ui.addCard(content, card, 0);
    }

    private void addComponentsSection(LinearLayout content, ScrollView scrollView) {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 22), Ui.dp(this, 18), Ui.dp(this, 22), Ui.dp(this, 8));
        header.addView(Ui.text(this, getString(R.string.home_group_components), 13,
                        R.color.text_secondary, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(Ui.text(this, getString(R.string.home_components_drag_hint), 12,
                R.color.text_tertiary, false));
        content.addView(header);

        appVolumeSwitch = new Switch(this);
        appVolumeSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Settings.setAppVolumeEntry(this, checked);
            refreshState();
        });

        moduleSwitch = new Switch(this);
        moduleSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Settings.setModuleEnabled(this, checked);
            refreshState();
        });

        componentList = new SortableComponentList(this);
        componentList.attachScrollView(scrollView);
        componentList.setOnOrderChangedListener(
                newOrder -> Settings.setComponentOrder(this, newOrder));
        componentList.setItems(buildComponentItems());

        LinearLayout card = Ui.card(this);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        card.addView(componentList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.addCard(content, card, 0);
    }

    private List<SortableComponentList.Item> buildComponentItems() {
        List<String> order = Settings.getComponentOrderList(this);
        List<SortableComponentList.Item> items = new ArrayList<>(order.size());
        for (String id : order) {
            switch (id) {
                case Settings.COMPONENT_APP_VOLUME -> items.add(new SortableComponentList.Item(
                        id,
                        getString(R.string.component_app_volume),
                        getString(R.string.component_app_volume_summary),
                        appVolumeSwitch));
                case Settings.COMPONENT_VOLUME -> items.add(new SortableComponentList.Item(
                        id,
                        getString(R.string.component_volume),
                        null,
                        null));
                case Settings.COMPONENT_SILENT -> items.add(new SortableComponentList.Item(
                        id,
                        getString(R.string.component_silent),
                        null,
                        null));
                case Settings.COMPONENT_DND -> items.add(new SortableComponentList.Item(
                        id,
                        getString(R.string.component_dnd),
                        null,
                        null));
                case Settings.COMPONENT_ANC -> items.add(new SortableComponentList.Item(
                        id,
                        getString(R.string.component_anc),
                        getString(R.string.component_anc_summary),
                        moduleSwitch));
                default -> {
                    // 已由 normalizeOrderList 过滤。
                }
            }
        }
        return items;
    }

    private void addVolumePanelSection(LinearLayout content) {
        content.addView(Ui.groupTitle(this, getString(R.string.home_group_volume_panel)));
        LinearLayout card = Ui.card(this);

        // 垂直位置
        LinearLayout positionBlock = Ui.column(this);
        positionBlock.setPadding(Ui.dp(this, 16), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout posHeader = new LinearLayout(this);
        posHeader.setOrientation(LinearLayout.HORIZONTAL);
        posHeader.setGravity(Gravity.CENTER_VERTICAL);
        posHeader.addView(Ui.text(this, getString(R.string.panel_vertical_position), 16,
                        R.color.text_primary, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        verticalValueView = Ui.text(this, "", 15, R.color.accent_color, true);
        posHeader.addView(verticalValueView);
        verticalResetButton = buildResetButton(view -> {
            Settings.resetPanelVerticalPosition(this);
            refreshState();
        });
        posHeader.addView(verticalResetButton, resetButtonParams());
        positionBlock.addView(posHeader);

        verticalSeekBar = buildSlider(Settings.MAX_PANEL_VERTICAL_POSITION);
        verticalSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser || Settings.hasCustomPanelVerticalPosition(MainActivity.this)) {
                    updateSliderHeader(verticalValueView, verticalResetButton, verticalSeekBar,
                            true, getString(R.string.panel_vertical_position_value, progress));
                }
                if (fromUser && !trackingVertical && !binding) {
                    Settings.setPanelVerticalPosition(MainActivity.this, progress);
                    refreshState();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                trackingVertical = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                trackingVertical = false;
                Settings.setPanelVerticalPosition(MainActivity.this, seekBar.getProgress());
                refreshState();
            }
        });
        LinearLayout.LayoutParams sliderParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sliderParams.topMargin = Ui.dp(this, 10);
        positionBlock.addView(verticalSeekBar, sliderParams);

        LinearLayout posLabels = new LinearLayout(this);
        posLabels.setOrientation(LinearLayout.HORIZONTAL);
        TextView topLabel = Ui.text(this, getString(R.string.panel_vertical_top), 12,
                R.color.text_tertiary, false);
        TextView centerLabel = Ui.text(this, getString(R.string.panel_vertical_center), 12,
                R.color.text_tertiary, false);
        centerLabel.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView bottomLabel = Ui.text(this, getString(R.string.panel_vertical_bottom), 12,
                R.color.text_tertiary, false);
        bottomLabel.setGravity(Gravity.END);
        posLabels.addView(topLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        posLabels.addView(centerLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        posLabels.addView(bottomLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        LinearLayout.LayoutParams labelsParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelsParams.topMargin = Ui.dp(this, 4);
        positionBlock.addView(posLabels, labelsParams);
        card.addView(positionBlock);

        Ui.addDivider(card);

        // 自动消失时间
        LinearLayout timeoutBlock = Ui.column(this);
        timeoutBlock.setPadding(Ui.dp(this, 16), Ui.dp(this, 14),
                Ui.dp(this, 16), Ui.dp(this, 14));
        LinearLayout timeoutHeader = new LinearLayout(this);
        timeoutHeader.setOrientation(LinearLayout.HORIZONTAL);
        timeoutHeader.setGravity(Gravity.CENTER_VERTICAL);
        timeoutHeader.addView(Ui.text(this, getString(R.string.panel_timeout_title), 16,
                        R.color.text_primary, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        timeoutValueView = Ui.text(this, "", 15, R.color.accent_color, true);
        timeoutHeader.addView(timeoutValueView);
        timeoutResetButton = buildResetButton(view -> {
            Settings.resetPanelTimeoutSeconds(this);
            refreshState();
        });
        timeoutHeader.addView(timeoutResetButton, resetButtonParams());
        timeoutBlock.addView(timeoutHeader);

        TextView timeoutSummary = Ui.text(this, getString(R.string.panel_timeout_summary), 13,
                R.color.text_secondary, false);
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        summaryParams.topMargin = Ui.dp(this, 3);
        timeoutBlock.addView(timeoutSummary, summaryParams);

        int timeoutRange = Settings.MAX_PANEL_TIMEOUT_SECONDS
                - Settings.MIN_PANEL_TIMEOUT_SECONDS;
        timeoutSeekBar = buildSlider(timeoutRange);
        timeoutSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int seconds = progress + Settings.MIN_PANEL_TIMEOUT_SECONDS;
                if (fromUser || Settings.hasCustomPanelTimeout(MainActivity.this)) {
                    updateSliderHeader(timeoutValueView, timeoutResetButton, timeoutSeekBar,
                            true, getString(R.string.panel_timeout_value, seconds));
                }
                if (fromUser && !trackingTimeout && !binding) {
                    Settings.setPanelTimeoutSeconds(MainActivity.this, seconds);
                    refreshState();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                trackingTimeout = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                trackingTimeout = false;
                int seconds = seekBar.getProgress() + Settings.MIN_PANEL_TIMEOUT_SECONDS;
                Settings.setPanelTimeoutSeconds(MainActivity.this, seconds);
                refreshState();
            }
        });
        timeoutBlock.addView(timeoutSeekBar, sliderParams);

        LinearLayout timeoutLabels = new LinearLayout(this);
        timeoutLabels.setOrientation(LinearLayout.HORIZONTAL);
        TextView minLabel = Ui.text(this, getString(R.string.panel_timeout_min), 12,
                R.color.text_tertiary, false);
        TextView maxLabel = Ui.text(this, getString(R.string.panel_timeout_max), 12,
                R.color.text_tertiary, false);
        maxLabel.setGravity(Gravity.END);
        timeoutLabels.addView(minLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        timeoutLabels.addView(maxLabel, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        timeoutBlock.addView(timeoutLabels, labelsParams);
        card.addView(timeoutBlock);

        Ui.addCard(content, card, 0);
    }

    private SeekBar buildSlider(int max) {
        SeekBar seekBar = new SeekBar(this);
        seekBar.setMax(max);
        seekBar.setSplitTrack(false);

        int trackHeight = Ui.dp(this, 4);
        int cornerRadius = Ui.dp(this, 2);
        GradientDrawable backgroundTrack = new GradientDrawable();
        backgroundTrack.setColor(getColor(R.color.slider_track));
        backgroundTrack.setCornerRadius(cornerRadius);
        backgroundTrack.setSize(-1, trackHeight);

        GradientDrawable activeTrack = new GradientDrawable();
        activeTrack.setColor(getColor(R.color.accent_color));
        activeTrack.setCornerRadius(cornerRadius);
        activeTrack.setSize(-1, trackHeight);

        ClipDrawable progressClip = new ClipDrawable(activeTrack, Gravity.START,
                ClipDrawable.HORIZONTAL);
        LayerDrawable layer = new LayerDrawable(new Drawable[]{backgroundTrack, progressClip});
        layer.setId(0, android.R.id.background);
        layer.setId(1, android.R.id.progress);
        layer.setLayerHeight(0, trackHeight);
        layer.setLayerGravity(0, Gravity.CENTER_VERTICAL);
        layer.setLayerHeight(1, trackHeight);
        layer.setLayerGravity(1, Gravity.CENTER_VERTICAL);
        seekBar.setProgressDrawable(layer);

        int thumbSize = Ui.dp(this, 18);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(getColor(R.color.accent_color));
        thumb.setSize(thumbSize, thumbSize);
        seekBar.setThumb(thumb);
        seekBar.setThumbOffset(thumbSize / 2);

        int horizontalPadding = Ui.dp(this, 9);
        seekBar.setPadding(horizontalPadding, Ui.dp(this, 6),
                horizontalPadding, Ui.dp(this, 6));
        seekBar.setMinimumHeight(Ui.dp(this, 32));
        return seekBar;
    }

    private void addModuleSettingsSection(LinearLayout content) {
        content.addView(Ui.groupTitle(this, getString(R.string.settings_group_module)));
        LinearLayout card = Ui.card(this);

        cycleSwitch = new Switch(this);
        cycleSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Settings.setCycleIncludesOff(this, checked);
            refreshState();
        });
        card.addView(Ui.row(this, getString(R.string.home_cycle_title), null, cycleSwitch, false));

        modeStrip = Ui.modeStrip(this, Settings.cycleIncludesOff(this));
        card.addView(modeStrip);
        card.addView(Ui.hint(this, getString(R.string.home_mode_hint)));
        Ui.addDivider(card);

        islandSwitch = new Switch(this);
        islandSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Settings.setIslandNotification(this, checked);
            refreshState();
        });
        card.addView(Ui.row(this, getString(R.string.settings_island_title),
                getString(R.string.settings_island_summary), islandSwitch, false));
        Ui.addCard(content, card, 0);
    }

    private void addAppSettingsSection(LinearLayout content) {
        content.addView(Ui.groupTitle(this, getString(R.string.settings_group_app)));
        appSettingsCard = Ui.card(this);
        LinearLayout card = appSettingsCard;

        hideIconSwitch = new Switch(this);
        hideIconSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (binding) {
                return;
            }
            Settings.setLauncherIconHidden(this, checked);
            refreshState();
        });
        card.addView(Ui.row(this, getString(R.string.settings_hide_icon_title),
                getString(R.string.settings_hide_icon_summary), hideIconSwitch, false));
        Ui.addDivider(card);

        View languageRow = Ui.row(this, getString(R.string.settings_language),
                getString(R.string.settings_language_system), Ui.chevron(this), true);
        languageSummary = findSummary(languageRow);
        languageRow.setOnClickListener(view -> ChoiceDialog.show(this,
                getString(R.string.settings_language),
                new String[]{
                        getString(R.string.settings_language_system),
                        getString(R.string.settings_language_zh),
                        getString(R.string.settings_language_en)},
                ChoiceDialog.indexOf(LANGUAGE_VALUES, Settings.getLanguage(this)),
                index -> {
                    Settings.setLanguage(this, LANGUAGE_VALUES[index]);
                    LocaleHelper.applyStored(this);
                    refreshState();
                }));
        card.addView(languageRow);
        Ui.addDivider(card);

        View themeRow = Ui.row(this, getString(R.string.settings_theme),
                getString(R.string.settings_theme_system), Ui.chevron(this), true);
        themeSummary = findSummary(themeRow);
        themeRow.setOnClickListener(view -> ChoiceDialog.show(this,
                getString(R.string.settings_theme),
                new String[]{
                        getString(R.string.settings_theme_system),
                        getString(R.string.settings_theme_light),
                        getString(R.string.settings_theme_dark)},
                ChoiceDialog.indexOf(THEME_VALUES, Settings.getThemeMode(this)),
                index -> {
                    Settings.setThemeMode(this, THEME_VALUES[index]);
                    ThemeHelper.applyStored(this);
                    refreshState();
                }));
        card.addView(themeRow);
        Ui.addDivider(card);

        View updateRow = Ui.row(this, getString(R.string.update_title),
                getString(R.string.update_summary, UpdateDialog.versionName(this)),
                Ui.chevron(this), true);
        updateRow.setOnClickListener(view -> UpdateDialog.show(this));
        card.addView(updateRow);

        Ui.addCard(content, card, 0);
    }

    private void addDevicesSection(LinearLayout content) {
        content.addView(Ui.groupTitle(this, getString(R.string.home_group_devices)));
        LinearLayout card = Ui.card(this);
        card.addView(Ui.row(this, R.drawable.ic_brand_xiaomi,
                getString(R.string.device_xiaomi), getString(R.string.device_xiaomi_note),
                getString(R.string.device_xiaomi_summary), null, false));
        Ui.addDivider(card);
        card.addView(Ui.row(this, R.drawable.ic_brand_apple,
                getString(R.string.device_apple), null,
                getString(R.string.device_apple_summary), null, false));
        Ui.addDivider(card);
        card.addView(moduleRow(R.drawable.ic_brand_sony, getString(R.string.device_sony),
                "SonyPods", SONY_PODS_URL));
        Ui.addDivider(card);
        card.addView(moduleRow(R.drawable.ic_brand_huawei, getString(R.string.device_huawei),
                "HuaweiPods", HUAWEI_PODS_URL));
        Ui.addDivider(card);
        card.addView(oppoModuleRow());
        Ui.addCard(content, card, 0);
    }

    /**
     * OppoPods 有上游与分支两个项目，先弹出二次选择再打开对应主页，用作者头像区分。
     */
    private View oppoModuleRow() {
        View row = Ui.row(this, R.drawable.ic_brand_oppo, getString(R.string.device_oppo), null,
                getString(R.string.device_oppo_pick_summary), Ui.chevron(this), true);
        row.setOnClickListener(view -> ProjectPickerDialog.show(this,
                getString(R.string.oppopods_pick_title),
                getString(R.string.oppopods_pick_summary),
                new ProjectPickerDialog.Entry[]{
                        new ProjectPickerDialog.Entry(R.drawable.avatar_leaf_lsgtky,
                                "Leaf-lsgtky",
                                getString(R.string.oppopods_pick_leaf_summary),
                                OPPO_PODS_UPSTREAM_URL),
                        new ProjectPickerDialog.Entry(R.drawable.avatar_1812z,
                                "1812z",
                                getString(R.string.oppopods_pick_1812z_summary),
                                OPPO_PODS_URL)}));
        return row;
    }

    private View moduleRow(int iconRes, String title, String moduleName, String url) {
        View row = Ui.row(this, iconRes, title, null,
                getString(R.string.device_needs_module, moduleName), Ui.chevron(this), true);
        row.setOnClickListener(view -> Ui.openUrl(this, url));
        return row;
    }

    private void addAboutSection(LinearLayout content) {
        content.addView(Ui.groupTitle(this, getString(R.string.home_group_about)));
        LinearLayout card = Ui.card(this);
        card.addView(Ui.row(this, getString(R.string.app_name),
                getString(R.string.about_module_summary), null, false));
        Ui.addDivider(card);
        card.addView(projectRow(R.string.about_current_project, R.string.about_current_summary,
                UpdateChecker.PROJECT_URL));
        Ui.addDivider(card);
        card.addView(projectRow(R.string.about_upstream_project, R.string.about_upstream_summary,
                UPSTREAM_PROJECT_URL));
        Ui.addCard(content, card, 0);
    }

    private View projectRow(int title, int summary, String url) {
        View row = Ui.row(this, getString(title), getString(summary) + "\n" + url,
                Ui.chevron(this), true);
        row.setOnClickListener(view -> Ui.openUrl(this, url));
        return row;
    }

    private ImageView buildResetButton(View.OnClickListener listener) {
        ImageView button = new ImageView(this);
        button.setImageResource(R.drawable.ic_reset);
        button.setImageTintList(ColorStateList.valueOf(getColor(R.color.icon_tint)));
        button.setContentDescription(getString(R.string.action_reset));
        button.setBackground(getDrawable(R.drawable.bg_row));
        button.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int pad = Ui.dp(this, 6);
        button.setPadding(pad, pad, pad, pad);
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams resetButtonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                Ui.dp(this, 32), Ui.dp(this, 32));
        params.leftMargin = Ui.dp(this, 6);
        return params;
    }

    private void updateSliderHeader(TextView valueView, ImageView resetButton, SeekBar seekBar,
                                    boolean customized, String customText) {
        valueView.setText(customized ? customText : getString(R.string.panel_value_default));
        valueView.setTextColor(getColor(
                customized ? R.color.accent_color : R.color.text_tertiary));
        if (seekBar != null) {
            seekBar.setAlpha(customized ? 1.0f : 0.6f);
        }
        if (resetButton != null) {
            resetButton.setEnabled(customized);
            resetButton.setClickable(customized);
            resetButton.setAlpha(customized ? 1.0f : 0.28f);
        }
    }

    private TextView findSummary(View row) {
        LinearLayout labels = (LinearLayout) ((LinearLayout) row).getChildAt(0);
        return (TextView) labels.getChildAt(1);
    }

    private void refreshState() {
        binding = true;
        boolean enabled = Settings.moduleEnabled(this);
        boolean includeOff = Settings.cycleIncludesOff(this);
        boolean hasVertical = Settings.hasCustomPanelVerticalPosition(this);
        int verticalDisplay = hasVertical
                ? Settings.getPanelVerticalPosition(this)
                : Settings.DEFAULT_PANEL_VERTICAL_SLIDER;
        boolean hasTimeout = Settings.hasCustomPanelTimeout(this);
        int timeoutDisplay = hasTimeout
                ? Settings.getPanelTimeoutSeconds(this)
                : Settings.DEFAULT_PANEL_TIMEOUT_SLIDER;

        appVolumeSwitch.setChecked(Settings.appVolumeEntry(this));
        moduleSwitch.setChecked(enabled);
        cycleSwitch.setChecked(includeOff);
        islandSwitch.setChecked(Settings.islandNotification(this));
        hideIconSwitch.setChecked(Settings.launcherIconHidden(this));

        verticalSeekBar.setProgress(verticalDisplay);
        updateSliderHeader(verticalValueView, verticalResetButton, verticalSeekBar,
                hasVertical, getString(R.string.panel_vertical_position_value, verticalDisplay));
        timeoutSeekBar.setProgress(timeoutDisplay - Settings.MIN_PANEL_TIMEOUT_SECONDS);
        updateSliderHeader(timeoutValueView, timeoutResetButton, timeoutSeekBar,
                hasTimeout, getString(R.string.panel_timeout_value, timeoutDisplay));
        binding = false;

        cycleSwitch.setEnabled(enabled);
        cycleSwitch.setAlpha(enabled ? 1.0f : 0.5f);
        Ui.updateModeStrip(modeStrip, enabled, includeOff);

        languageSummary.setText(switch (Settings.getLanguage(this)) {
            case Settings.LANGUAGE_ZH -> getString(R.string.settings_language_zh);
            case Settings.LANGUAGE_EN -> getString(R.string.settings_language_en);
            default -> getString(R.string.settings_language_system);
        });
        themeSummary.setText(switch (Settings.getThemeMode(this)) {
            case Settings.THEME_LIGHT -> getString(R.string.settings_theme_light);
            case Settings.THEME_DARK -> getString(R.string.settings_theme_dark);
            default -> getString(R.string.settings_theme_system);
        });
        refreshStatusCard();
    }

    private void refreshStatusCard() {
        if (statusSummary == null) {
            return;
        }
        boolean connected = HookStatus.anyAlive();
        statusSummary.setText(getString(probing
                ? R.string.status_checking
                : (connected ? R.string.status_connected : R.string.status_disconnected)));
        statusSummary.setTextColor(getColor(probing
                ? R.color.text_secondary
                : (connected ? R.color.status_connected : R.color.status_disconnected)));
        Ui.tintStatusDot(statusDot, connected);
        statusDetail.setText(getString(R.string.settings_status_detail,
                HookStatus.describe(this, HookStatus.SYSTEM_UI),
                HookStatus.describe(this, HookStatus.BLUETOOTH_EXTENSION),
                HookStatus.describe(this, HookStatus.MISOUND)));
    }

    private void probeStatus() {
        probing = true;
        HookStatus.beginProbe(this);
        refreshStatusCard();
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(() -> {
            probing = false;
            refreshStatusCard();
        }, 1200L);
    }
}