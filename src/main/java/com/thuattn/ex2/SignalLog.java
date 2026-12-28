package com.thuattn.ex2;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.Map;

/** Ghi lại mỗi lần tín hiệu đổi giá trị, giữ tối đa max dòng mới nhất. */
public final class SignalLog {
    private final int max;
    private final ArrayDeque<String> lines = new ArrayDeque<String>();
    private final Map<Signals, String> last = new EnumMap<Signals, String>(Signals.class);

    public SignalLog(int max) {
        this.max = max;
    }

    public synchronized void record(String time, Map<Signals, Reading> now) {
        for (Map.Entry<Signals, Reading> e : now.entrySet()) {
            String raw = e.getValue().raw;
            String old = last.put(e.getKey(), raw);
            if (old != null && !old.equals(raw)) add(time + " " + e.getKey().name() + ": " + old + " -> " + raw);
        }
    }

    public synchronized void add(String line) {
        lines.addLast(line);
        while (lines.size() > max) lines.removeFirst();
    }

    public synchronized String report(String header) {
        StringBuilder b = new StringBuilder(header).append("\n\n== Giá trị hiện tại ==\n").append(table());
        b.append("\n== Thay đổi ==\n");
        for (String s : lines) b.append(s).append('\n');
        return b.toString();
    }

    public synchronized String events() {
        StringBuilder b = new StringBuilder();
        for (String s : lines) b.append(s).append('\n');
        return b.toString();
    }

    public synchronized String table() {
        StringBuilder b = new StringBuilder();
        for (Signals s : Signals.values()) {
            String v = last.get(s);
            b.append(s.label).append(" | ").append(s.name()).append(" 0x").append(Integer.toHexString(s.id))
             .append(" @").append(s.area).append(" = ").append(v == null ? "chưa đọc" : v).append('\n');
        }
        return b.toString();
    }
}
