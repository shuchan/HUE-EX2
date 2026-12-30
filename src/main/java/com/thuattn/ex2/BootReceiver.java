package com.thuattn.ex2;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        // Sau khi tự cập nhật, hệ thống đóng app; chạy lại dịch vụ nền.
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            BackgroundService.bootLog(c, "Nhận " + i.getAction() + ", khởi động cùng xe " + (new Memory(c).autoStart() ? "bật" : "tắt"));
            if (Workshop.on(c)) {
                Workshop.start(c);
                return;
            }
            Memory m = new Memory(c);
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && !MainActivity.visible) m.quiet(!m.autoStart());
            BackgroundService.start(c);
        }
    }
}
