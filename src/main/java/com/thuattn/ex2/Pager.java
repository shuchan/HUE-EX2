package com.thuattn.ex2;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.OverScroller;

/** Các trang đặt cạnh nhau, vuốt ngang để đổi. Mỗi trang rộng bằng khung. */
final class Pager extends ViewGroup {
    interface Listener {
        void page(int index);
    }

    private static final int FLING_DP = 500;
    private final OverScroller scroller;
    private final Listener listener;
    private final int slop;
    private final float density;
    private VelocityTracker velocity;
    private float downX;
    private float downY;
    private float lastX;
    private boolean dragging;
    private int page;

    Pager(Context c, Listener listener) {
        super(c);
        this.listener = listener;
        scroller = new OverScroller(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        density = getResources().getDisplayMetrics().density;
    }

    int page() { return page; }

    /** Bấm menu: hiện trang ngay, không trượt qua các trang ở giữa. */
    void open(int index) {
        scroller.abortAnimation();
        page = Math.max(0, Math.min(getChildCount() - 1, index));
        scrollTo(page * getWidth(), 0);
        listener.page(page);
    }

    /** Vuốt: trượt tiếp từ chỗ ngón tay thả ra. */
    private void slide(int index) {
        page = Math.max(0, Math.min(getChildCount() - 1, index));
        int target = page * getWidth();
        scroller.startScroll(getScrollX(), 0, target - getScrollX(), 0, 280);
        postInvalidateOnAnimation();
        listener.page(page);
    }

    /** Trang sẽ dừng lại sau khi thả tay. velocity dương là vuốt sang phải. */
    static int settle(int page, int count, float moved, float width, float velocity, float fling) {
        int next = page;
        if (moved < 0 && (velocity < -fling || -moved > width / 3)) next++;
        else if (moved > 0 && (velocity > fling || moved > width / 3)) next--;
        return Math.max(0, Math.min(count - 1, next));
    }

    @Override protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        int height = MeasureSpec.getSize(h);
        for (int i = 0; i < getChildCount(); i++) {
            getChildAt(i).measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
        }
        setMeasuredDimension(width, height);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l;
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).layout(i * w, 0, (i + 1) * w, b - t);
        if (changed) scrollTo(page * w, 0);
    }

    @Override public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), 0);
            postInvalidateOnAnimation();
        }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                lastX = downX;
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(e.getX() - downX);
                float dy = Math.abs(e.getY() - downY);
                if (dx > slop * 2 && dx > dy * 1.5f) {
                    dragging = true;
                    lastX = e.getX();
                    scroller.abortAnimation();
                }
                break;
            default:
                break;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (velocity == null) velocity = VelocityTracker.obtain();
        velocity.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                lastX = downX;
                break;
            case MotionEvent.ACTION_MOVE:
                float x = e.getX();
                if (!dragging && Math.abs(x - downX) > slop * 2) {
                    dragging = true;
                    lastX = x;
                }
                if (dragging) {
                    int max = (getChildCount() - 1) * getWidth();
                    scrollTo(Math.max(0, Math.min(max, getScrollX() + Math.round(lastX - x))), 0);
                    lastX = x;
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    velocity.computeCurrentVelocity(1000);
                    slide(settle(page, getChildCount(), e.getX() - downX, getWidth(), velocity.getXVelocity(), FLING_DP * density));
                }
                end();
                break;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) slide(page);
                end();
                break;
            default:
                break;
        }
        return true;
    }

    private void end() {
        dragging = false;
        if (velocity != null) velocity.recycle();
        velocity = null;
    }

    @Override public boolean shouldDelayChildPressedState() { return false; }

    void add(View v) { addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)); }
}
