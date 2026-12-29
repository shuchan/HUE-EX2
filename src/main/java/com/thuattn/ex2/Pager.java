package com.thuattn.ex2;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

/** Các trang đặt cạnh nhau, chỉ đổi bằng menu (không vuốt). Mỗi trang rộng bằng khung. */
final class Pager extends ViewGroup {
    interface Listener {
        void page(int index);
    }

    private final Listener listener;
    private int page;

    Pager(Context c, Listener listener) {
        super(c);
        this.listener = listener;
    }

    int page() { return page; }

    void open(int index) {
        page = Math.max(0, Math.min(getChildCount() - 1, index));
        scrollTo(page * getWidth(), 0);
        listener.page(page);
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

    @Override public boolean shouldDelayChildPressedState() { return false; }

    void add(View v) { addView(v, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)); }
}
