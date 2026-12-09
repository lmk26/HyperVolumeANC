package io.github.lmk26.hypervolumedeck;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 可拖动排序的面板组件列表：支持按住左侧拖动手柄直接拖动，或长按条目主体拖动排序。
 */
final class SortableComponentList extends LinearLayout {
    interface OnOrderChangedListener {
        void onOrderChanged(List<String> newOrder);
    }

    static final class Item {
        final String id;
        final String title;
        final String summary;
        final Switch toggle;

        Item(String id, String title, String summary, Switch toggle) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.toggle = toggle;
        }
    }

    private static final long LONG_PRESS_TIMEOUT_MS = 300L;
    private static final long SWAP_ANIM_MS = 150L;
    private static final int AUTO_SCROLL_EDGE_DP = 56;
    private static final int AUTO_SCROLL_MAX_STEP_DP = 10;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int touchSlop;
    private final int edgeZonePx;
    private final int maxScrollStepPx;
    private final List<String> initialOrder = new ArrayList<>();

    private ScrollView hostScrollView;
    private OnOrderChangedListener orderChangedListener;

    private View candidateRow;
    private View draggingRow;
    private float downRawX;
    private float downRawY;
    private float lastRawY;
    private float dragOriginRawY;
    private boolean swapLocked;
    private boolean autoScrolling;

    private final Runnable longPressTask = () -> {
        if (candidateRow != null && draggingRow == null) {
            startDrag(candidateRow, lastRawY);
            sendCancelToChildren();
        }
    };

    private final Runnable autoScrollTask = new Runnable() {
        @Override
        public void run() {
            if (draggingRow == null || hostScrollView == null) {
                autoScrolling = false;
                return;
            }
            int[] scrollLoc = new int[2];
            hostScrollView.getLocationOnScreen(scrollLoc);
            int top = scrollLoc[1];
            int bottom = top + hostScrollView.getHeight();

            int delta = 0;
            if (lastRawY < top + edgeZonePx) {
                float ratio = Math.min(1f, (top + edgeZonePx - lastRawY) / edgeZonePx);
                delta = -Math.max(1, Math.round(maxScrollStepPx * ratio));
            } else if (lastRawY > bottom - edgeZonePx) {
                float ratio = Math.min(1f, (lastRawY - (bottom - edgeZonePx)) / edgeZonePx);
                delta = Math.max(1, Math.round(maxScrollStepPx * ratio));
            }

            if (delta != 0) {
                int before = hostScrollView.getScrollY();
                hostScrollView.scrollBy(0, delta);
                int scrolled = hostScrollView.getScrollY() - before;
                if (scrolled != 0) {
                    dragOriginRawY -= scrolled;
                    updateDraggingPosition();
                }
                postOnAnimation(this);
            } else {
                autoScrolling = false;
            }
        }
    };

    SortableComponentList(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        this.edgeZonePx = Ui.dp(context, AUTO_SCROLL_EDGE_DP);
        this.maxScrollStepPx = Ui.dp(context, AUTO_SCROLL_MAX_STEP_DP);
    }

    void attachScrollView(ScrollView scrollView) {
        this.hostScrollView = scrollView;
    }

    void setOnOrderChangedListener(OnOrderChangedListener listener) {
        this.orderChangedListener = listener;
    }

    void setItems(List<Item> items) {
        removeAllViews();
        for (Item item : items) {
            addView(buildRowView(item), new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        updateDividers();
    }

    List<String> getOrder() {
        List<String> result = new ArrayList<>(getChildCount());
        for (int index = 0; index < getChildCount(); index++) {
            RowHolder holder = (RowHolder) getChildAt(index).getTag();
            if (holder != null) {
                result.add(holder.id);
            }
        }
        return result;
    }

    private View buildRowView(Item item) {
        Context context = getContext();
        LinearLayout container = Ui.column(context);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(Ui.dp(context, 10), Ui.dp(context, 14),
                Ui.dp(context, 16), Ui.dp(context, 14));

        ImageView handle = new ImageView(context);
        handle.setImageResource(R.drawable.ic_drag_handle);
        handle.setImageTintList(ColorStateList.valueOf(context.getColor(R.color.text_tertiary)));
        handle.setScaleType(ImageView.ScaleType.CENTER);
        handle.setPadding(Ui.dp(context, 8), Ui.dp(context, 8),
                Ui.dp(context, 8), Ui.dp(context, 8));
        handle.setContentDescription(item.title);
        LayoutParams handleParams = new LayoutParams(Ui.dp(context, 36), Ui.dp(context, 36));
        handleParams.rightMargin = Ui.dp(context, 6);
        content.addView(handle, handleParams);

        LinearLayout labels = Ui.column(context);
        TextView titleView = Ui.text(context, item.title, 16, R.color.text_primary, true);
        labels.addView(titleView, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (item.summary != null && !item.summary.isEmpty()) {
            TextView summaryView = Ui.text(context, item.summary, 13, R.color.text_secondary, false);
            summaryView.setLineSpacing(Ui.dp(context, 1), 1.15f);
            LayoutParams summaryParams = new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            summaryParams.topMargin = Ui.dp(context, 3);
            labels.addView(summaryView, summaryParams);
        }
        content.addView(labels, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

        if (item.toggle != null) {
            if (item.toggle.getParent() instanceof ViewGroup oldParent) {
                oldParent.removeView(item.toggle);
            }
            LayoutParams switchParams = new LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            switchParams.leftMargin = Ui.dp(context, 12);
            content.addView(item.toggle, switchParams);
        }

        container.addView(content, new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(context);
        divider.setBackgroundColor(context.getColor(R.color.divider_color));
        LayoutParams dividerParams = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(context, 0.5f)));
        dividerParams.leftMargin = Ui.dp(context, 16);
        dividerParams.rightMargin = Ui.dp(context, 16);
        container.addView(divider, dividerParams);

        container.setTag(new RowHolder(item.id, handle, item.toggle, divider));
        return container;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                lastRawY = downRawY;
                candidateRow = findRowAt(downRawX, downRawY);
                if (candidateRow != null) {
                    RowHolder holder = (RowHolder) candidateRow.getTag();
                    if (holder != null && isInsideView(holder.toggle, downRawX, downRawY)) {
                        // 点击在 Switch 上时不拦截，保留原生开关交互。
                        candidateRow = null;
                    } else if (holder != null && isInsideHandle(holder.handle, downRawX, downRawY)) {
                        startDrag(candidateRow, downRawY);
                        return true;
                    } else {
                        handler.postDelayed(longPressTask, LONG_PRESS_TIMEOUT_MS);
                        return true;
                    }
                }
            }
            case MotionEvent.ACTION_MOVE -> {
                lastRawY = event.getRawY();
                if (draggingRow != null) {
                    requestDisallowScroll(true);
                    updateDraggingPosition();
                    maybeStartAutoScroll();
                    return true;
                }
                if (candidateRow != null && (Math.abs(event.getRawX() - downRawX) > touchSlop
                        || Math.abs(event.getRawY() - downRawY) > touchSlop)) {
                    cancelPendingLongPress();
                    candidateRow = null;
                }
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPendingLongPress();
                if (draggingRow != null) {
                    finishDrag();
                    return true;
                }
                candidateRow = null;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPendingLongPress();
        removeCallbacks(autoScrollTask);
        super.onDetachedFromWindow();
    }

    private void startDrag(View row, float rawY) {
        if (row == null) {
            return;
        }
        cancelPendingLongPress();
        draggingRow = row;
        dragOriginRawY = rawY;
        lastRawY = rawY;
        swapLocked = false;
        initialOrder.clear();
        initialOrder.addAll(getOrder());

        requestDisallowScroll(true);
        row.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        row.animate().cancel();
        row.setScaleX(1.01f);
        row.setScaleY(1.01f);
        row.setElevation(Ui.dp(getContext(), 6));
        row.setTranslationZ(Ui.dp(getContext(), 4));
        GradientDrawable highlight = new GradientDrawable();
        highlight.setColor(getContext().getColor(R.color.drag_item_highlight));
        highlight.setCornerRadius(Ui.dp(getContext(), 16));
        row.setBackground(highlight);
        // 拖动期间把所有分隔线隐掉或保留未拖动条目，松手后再统一刷新。
        updateDividers();
    }

    private void updateDraggingPosition() {
        if (draggingRow == null) {
            return;
        }
        draggingRow.setTranslationY(lastRawY - dragOriginRawY);
        checkSwap();
    }

    private void checkSwap() {
        if (draggingRow == null || swapLocked) {
            return;
        }
        int currentIndex = indexOfChild(draggingRow);
        if (currentIndex < 0) {
            return;
        }
        float dragCenterY = draggingRow.getTop()
                + draggingRow.getHeight() / 2.0f
                + draggingRow.getTranslationY();

        if (currentIndex > 0) {
            View prev = getChildAt(currentIndex - 1);
            float prevCenterY = prev.getTop() + prev.getHeight() / 2.0f;
            if (dragCenterY < prevCenterY) {
                swapWithNeighbor(currentIndex, prev, -prev.getHeight(), -draggingRow.getHeight());
                return;
            }
        }
        if (currentIndex < getChildCount() - 1) {
            View next = getChildAt(currentIndex + 1);
            float nextCenterY = next.getTop() + next.getHeight() / 2.0f;
            if (dragCenterY > nextCenterY) {
                swapWithNeighbor(currentIndex, next, next.getHeight(), draggingRow.getHeight());
            }
        }
    }

    private void swapWithNeighbor(int dragIndex, View neighbor,
                                  int originShiftY, int neighborStartTransY) {
        swapLocked = true;
        // 通过搬移邻居而不是搬移 draggingRow，确保拖动中的条目不脱离视图树。
        removeView(neighbor);
        addView(neighbor, dragIndex);
        dragOriginRawY += originShiftY;
        draggingRow.setTranslationY(lastRawY - dragOriginRawY);

        neighbor.animate().cancel();
        neighbor.setTranslationY(neighborStartTransY);
        neighbor.animate()
                .translationY(0f)
                .setDuration(SWAP_ANIM_MS)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        draggingRow.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        updateDividers();
        postOnAnimation(() -> swapLocked = false);
    }

    private void finishDrag() {
        View row = draggingRow;
        draggingRow = null;
        candidateRow = null;
        autoScrolling = false;
        removeCallbacks(autoScrollTask);
        requestDisallowScroll(false);

        if (row != null) {
            row.animate()
                    .translationY(0f)
                    .scaleX(1.0f)
                    .scaleY(1.0f)
                    .setDuration(SWAP_ANIM_MS)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        row.setElevation(0f);
                        row.setTranslationZ(0f);
                        row.setBackground(null);
                        updateDividers();
                    })
                    .start();
        }
        updateDividers();

        List<String> updatedOrder = getOrder();
        if (!updatedOrder.equals(initialOrder) && orderChangedListener != null) {
            orderChangedListener.onOrderChanged(Collections.unmodifiableList(updatedOrder));
        }
    }

    private void maybeStartAutoScroll() {
        if (autoScrolling || hostScrollView == null || draggingRow == null) {
            return;
        }
        int[] scrollLoc = new int[2];
        hostScrollView.getLocationOnScreen(scrollLoc);
        int top = scrollLoc[1];
        int bottom = top + hostScrollView.getHeight();
        if (lastRawY < top + edgeZonePx || lastRawY > bottom - edgeZonePx) {
            autoScrolling = true;
            postOnAnimation(autoScrollTask);
        }
    }

    private void updateDividers() {
        int count = getChildCount();
        for (int index = 0; index < count; index++) {
            View child = getChildAt(index);
            RowHolder holder = (RowHolder) child.getTag();
            if (holder == null) {
                continue;
            }
            boolean isLast = index == count - 1;
            boolean isDragging = child == draggingRow;
            holder.divider.setVisibility(isLast || isDragging ? GONE : VISIBLE);
        }
    }

    private void cancelPendingLongPress() {
        handler.removeCallbacks(longPressTask);
    }

    private void sendCancelToChildren() {
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

    private void requestDisallowScroll(boolean disallow) {
        ViewParent parent = getParent();
        while (parent != null) {
            parent.requestDisallowInterceptTouchEvent(disallow);
            parent = parent.getParent();
        }
    }

    private View findRowAt(float rawX, float rawY) {
        for (int index = 0; index < getChildCount(); index++) {
            View child = getChildAt(index);
            if (isInsideView(child, rawX, rawY)) {
                return child;
            }
        }
        return null;
    }

    private boolean isInsideHandle(View handle, float rawX, float rawY) {
        if (handle == null) {
            return false;
        }
        int[] loc = new int[2];
        handle.getLocationOnScreen(loc);
        int pad = Ui.dp(getContext(), 6);
        return rawX >= loc[0] - pad
                && rawX <= loc[0] + handle.getWidth() + pad
                && rawY >= loc[1] - pad
                && rawY <= loc[1] + handle.getHeight() + pad;
    }

    private static boolean isInsideView(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != VISIBLE) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return rawX >= loc[0]
                && rawX <= loc[0] + view.getWidth()
                && rawY >= loc[1]
                && rawY <= loc[1] + view.getHeight();
    }

    private static final class RowHolder {
        final String id;
        final View handle;
        final View toggle;
        final View divider;

        RowHolder(String id, View handle, View toggle, View divider) {
            this.id = id;
            this.handle = handle;
            this.toggle = toggle;
            this.divider = divider;
        }
    }
}