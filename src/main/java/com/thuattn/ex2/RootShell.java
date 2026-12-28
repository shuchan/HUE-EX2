package com.thuattn.ex2;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Chạy lệnh shell qua ADB của chính đầu xe (cổng 5555, đã mở khi cài app), vì vài lệnh mạng app thường không được gọi.
 * Chỉ truyền lệnh cố định viết sẵn trong mã, không bao giờ ghép chữ từ bên ngoài.
 * shortcut: không ký khóa ADB vì xe 1121 không đòi; xe nào đòi thì báo lỗi, khi đó mới cần thêm.
 */
final class RootShell {
    static final int PORT = 5555;
    static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, WRTE = 0x45545257, CLSE = 0x45534c43;
    private static final int MAX = 4096;

    private RootShell() { }

    static String run(int port, String command) throws IOException {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress("127.0.0.1", port), 3000);
            s.setSoTimeout(20000);
            DataInputStream in = new DataInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            send(out, CNXN, 0x01000000, MAX, "host::\0".getBytes("UTF-8"));
            int[] head = new int[3];
            read(in, head);
            if (head[0] == AUTH) throw new IOException("ADB của xe đòi khóa");
            if (head[0] != CNXN) throw new IOException("ADB của xe trả lời lạ");
            send(out, OPEN, 1, 0, ("shell:" + command + "\0").getBytes("UTF-8"));
            ByteArrayOutputStream said = new ByteArrayOutputStream();
            while (true) {
                byte[] data = read(in, head);
                if (head[0] == CLSE) return said.toString("UTF-8");
                if (head[0] != WRTE) continue;
                said.write(data);
                send(out, OKAY, 1, head[1], new byte[0]);
            }
        } finally {
            s.close();
        }
    }

    static void send(OutputStream out, int what, int a, int b, byte[] data) throws IOException {
        int sum = 0;
        for (byte x : data) sum += x & 255;
        out.write(ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(what).putInt(a).putInt(b).putInt(data.length).putInt(sum).putInt(~what).put(data).array());
        out.flush();
    }

    /** head nhận {lệnh, tham số 1, tham số 2}. */
    static byte[] read(DataInputStream in, int[] head) throws IOException {
        byte[] h = new byte[24];
        in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 3; i++) head[i] = b.getInt();
        int size = b.getInt();
        if (size < 0 || size > 1 << 20) throw new IOException("Gói ADB sai cỡ");
        byte[] data = new byte[size];
        in.readFully(data);
        return data;
    }
}
