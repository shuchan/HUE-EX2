package com.thuattn.ex2;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.view.MotionEvent;

/** Các trang trong một thẻ của Trang chủ, vuốt ngang để đổi. */
final class Swipe extends Pager {
    private final int slop;
    private float downX, downY;
    private boolean dragging;
    private ObjectAnimator slide;

    Swipe(Context c, Listener listener) {
        super(c, listener);
        // Rộng hơn mức của Android: ngón tay hay rung khi ngồi trên xe, chạm nút không được hiểu thành vuốt.
        slop = Ui.dp(c, 24);
    }

    /** Trang tới sau khi thả tay. dx âm là vuốt sang trái. */
    static int target(int page, int count, float dx, int width) {
        int to = Math.abs(dx) < width / 8f ? page : dx < 0 ? page + 1 : page - 1;
        return Math.max(0, Math.min(count - 1, to));
    }

    @Override void open(int index) {
        int from = getScrollX();
        super.open(index);
        int to = getScrollX();
        if (from == to) return;
        slide = ObjectAnimator.ofInt(this, "scrollX", from, to).setDuration(220);
        slide.start();
    }

    private boolean moved(MotionEvent e) {
        if (dragging) return true;
        float dx = Math.abs(e.getX() - downX);
        if (dx < slop || dx < Math.abs(e.getY() - downY)) return false;
        dragging = true;
        getParent().requestDisallowInterceptTouchEvent(true);
        return true;
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (slide != null) slide.end();
            downX = e.getX();
            downY = e.getY();
            dragging = false;
        }
        return e.getActionMasked() == MotionEvent.ACTION_MOVE && moved(e);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        float dx = e.getX() - downX;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (moved(e)) scrollTo(Math.max(0, Math.min((getChildCount() - 1) * getWidth(), Math.round(page() * getWidth() - dx))), 0);
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) open(target(page(), getChildCount(), dx, getWidth()));
                break;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) open(page());
                break;
            default: break;
        }
        return true;
    }
}
