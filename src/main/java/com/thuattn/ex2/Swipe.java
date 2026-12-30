package com.thuattn.ex2;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.View;

/** Các trang trong một thẻ của Trang chủ, vuốt ngang để đổi; hết trang cuối thì về trang đầu và ngược lại. */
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

    /** Đi mấy trang sau khi thả tay: 1 tới, -1 lùi, 0 đứng yên. dx âm là vuốt sang trái. */
    static int step(float dx, int count, int width) {
        return count < 2 || Math.abs(dx) < width / 8f ? 0 : dx < 0 ? 1 : -1;
    }

    /** Trang kế theo vòng tròn. */
    static int around(int page, int step, int count) { return (page + step + count) % count; }

    @Override void open(int index) {
        settle();
        int from = getScrollX();
        super.open(index);
        slide(from);
    }

    /** Thả tay: đi tiếp step trang từ chỗ đang kéo. */
    private void go(int step) {
        View old = getChildAt(page());
        int offset = getScrollX() - old.getLeft();
        flat();
        super.open(around(page(), step, getChildCount()));
        int to = getScrollX();
        // Trang cũ đứng ngay cạnh trang mới, kể cả khi hai trang ở hai đầu.
        if (step == 0) beside(offset);
        else old.setTranslationX(to - step * getWidth() - old.getLeft());
        slide(to - step * getWidth() + offset);
    }

    /** Đặt trang phía đang kéo tới sát trang đang xem. offset dương là đang kéo về trang sau. */
    private void beside(int offset) {
        if (offset == 0) return;
        int step = offset > 0 ? 1 : -1;
        View next = getChildAt(around(page(), step, getChildCount()));
        next.setTranslationX((page() + step) * getWidth() - next.getLeft());
    }

    private void slide(int from) {
        int to = getScrollX();
        if (from == to) {
            flat();
            return;
        }
        slide = ObjectAnimator.ofInt(this, "scrollX", from, to).setDuration(220);
        slide.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                slide = null;
                flat();
            }
        });
        slide.start();
    }

    private void settle() {
        if (slide != null) slide.end();
    }

    private void flat() {
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setTranslationX(0);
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
            settle();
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
                // Ô một trang: không trượt, nhưng kéo cũng không được tính là chạm.
                if (moved(e) && getChildCount() > 1) {
                    int offset = Math.max(-getWidth(), Math.min(getWidth(), Math.round(-dx)));
                    flat();
                    beside(offset);
                    scrollTo(page() * getWidth() + offset, 0);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragging) go(step(dx, getChildCount(), getWidth()));
                break;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) go(0);
                break;
            default: break;
        }
        return true;
    }
}
