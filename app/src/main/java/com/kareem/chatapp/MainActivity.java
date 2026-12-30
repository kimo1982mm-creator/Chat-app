package com.kareem.chatapp;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.view.View;
import android.widget.*;

import java.io.*;
import java.net.*;
import java.util.UUID;

public class MainActivity extends Activity {

    LinearLayout layout;
    EditText nameInput, roomInput, messageInput;
    TextView messages, status;
    ScrollView scroll;

    String username, room, topic;

    Socket socket;
    InputStream input;
    OutputStream output;

    Handler handler = new Handler();

    volatile boolean connected = false;
    volatile boolean running = false;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        showLogin();
    }

    void setup() {
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(15, 15, 15, 15);
        layout.setBackgroundColor(0xfff0f2f5);
        setContentView(layout);
    }

    TextView label(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(18);
        t.setPadding(5, 12, 5, 12);
        return t;
    }

    void showLogin() {
        disconnect();
        setup();

        layout.addView(label("💬 شات اب Android 4.2"));

        nameInput = new EditText(this);
        nameInput.setHint("اسمك");
        nameInput.setSingleLine(true);
        layout.addView(nameInput);

        roomInput = new EditText(this);
        roomInput.setHint("رمز الجروب");
        roomInput.setSingleLine(true);
        layout.addView(roomInput);

        Button join = new Button(this);
        join.setText("دخول الدردشة");
        layout.addView(join);

        join.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                username = nameInput.getText().toString().trim();
                room = roomInput.getText().toString().trim();

                if (username.length() == 0 ||
                    username.length() > 30 ||
                    !room.matches("[A-Za-z0-9_-]{8,48}")) {

                    Toast.makeText(
                        MainActivity.this,
                        "اكتب اسمك ورمز جروب صحيح",
                        Toast.LENGTH_LONG
                    ).show();

                    return;
                }

                showChat();
            }
        });
    }

    void showChat() {
        setup();

        topic = "sohabchat/legacy/" + room;

        layout.addView(label("👥 الجروب: " + room));

        status = label("جاري الاتصال...");
        layout.addView(status);

        scroll = new ScrollView(this);
        messages = label("");
        scroll.addView(messages);

        layout.addView(
            scroll,
            new LinearLayout.LayoutParams(-1, 0, 1)
        );

        messageInput = new EditText(this);
        messageInput.setHint("اكتب رسالة");
        layout.addView(messageInput);

        Button send = new Button(this);
        send.setText("إرسال");
        layout.addView(send);

        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                final String text =
                    messageInput.getText().toString().trim();

                if (text.length() == 0) {
                    return;
                }

                if (!connected) {
                    status.setText("غير متصل بالسيرفر");
                    return;
                }

                messageInput.setText("");

                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            publish(username + ": " + text);
                        } catch (Exception e) {
                            setStatus("فشل إرسال الرسالة");
                        }
                    }
                }).start();
            }
        });

        Button back = new Button(this);
        back.setText("تغيير الجروب");
        layout.addView(back);

        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showLogin();
            }
        });

        connect();
    }

    void connect() {
        running = true;

        new Thread(new Runnable() {
            @Override
            public void run() {

                try {
                    socket = new Socket();

                    socket.connect(
                        new InetSocketAddress(
                            "broker.emqx.io",
                            1883
                        ),
                        12000
                    );

                    socket.setSoTimeout(45000);

                    input = socket.getInputStream();
                    output = socket.getOutputStream();

                    ByteArrayOutputStream body =
                        new ByteArrayOutputStream();

                    writeUTF(body, "MQTT");

                    body.write(new byte[]{
                        4, 2, 0, 60
                    });

                    writeUTF(
                        body,
                        "chat-" +
                        UUID.randomUUID()
                            .toString()
                            .substring(0, 8)
                    );

                    packet(0x10, body.toByteArray());

                    int type = input.read();
                    int length = readLength();

                    byte[] response = readBytes(length);

                    if (type != 0x20 ||
                        response.length < 2 ||
                        response[1] != 0) {

                        throw new IOException(
                            "MQTT connection failed"
                        );
                    }

                    body.reset();
                    body.write(new byte[]{0, 1});

                    writeUTF(body, topic);
                    body.write(0);

                    packet(0x82, body.toByteArray());

                    connected = true;
                    setStatus("متصل ✅");

                    while (running) {

                        try {
                            type = input.read();

                            if (type < 0) {
                                break;
                            }

                            length = readLength();

                            if (length > 65536) {
                                break;
                            }

                            byte[] data = readBytes(length);

                            if ((type >> 4) == 3 &&
                                data.length > 2) {

                                int n =
                                    ((data[0] & 255) << 8) |
                                    (data[1] & 255);

                                int offset = n + 2;

                                if ((type & 6) != 0) {
                                    offset += 2;
                                }

                                if (offset <= data.length) {

                                    String msg = new String(
                                        data,
                                        offset,
                                        data.length - offset,
                                        "UTF-8"
                                    );

                                    addMessage(msg);
                                }
                            }

                            packet(0xc0, new byte[0]);

                        } catch (SocketTimeoutException e) {
                            packet(0xc0, new byte[0]);
                        }
                    }

                } catch (Exception e) {

                    setStatus("تعذر الاتصال بالسيرفر");

                } finally {

                    connected = false;
                }
            }
        }).start();
    }

    synchronized void publish(String text)
        throws Exception {

        ByteArrayOutputStream body =
            new ByteArrayOutputStream();

        writeUTF(body, topic);

        body.write(
            text.getBytes("UTF-8")
        );

        packet(0x30, body.toByteArray());
    }

    synchronized void packet(
        int type,
        byte[] data
    ) throws IOException {

        output.write(type);

        int n = data.length;

        do {
            int digit = n % 128;
            n = n / 128;

            if (n > 0) {
                digit |= 128;
            }

            output.write(digit);

        } while (n > 0);

        output.write(data);
        output.flush();
    }

    void writeUTF(
        OutputStream out,
        String text
    ) throws IOException {

        byte[] bytes =
            text.getBytes("UTF-8");

        out.write(bytes.length >> 8);
        out.write(bytes.length & 255);
        out.write(bytes);
    }

    int readLength() throws IOException {

        int value = 0;
        int multiplier = 1;

        for (int i = 0; i < 4; i++) {

            int digit = input.read();

            if (digit < 0) {
                throw new EOFException();
            }

            value +=
                (digit & 127) * multiplier;

            if ((digit & 128) == 0) {
                return value;
            }

            multiplier *= 128;
        }

        throw new IOException("Invalid packet");
    }

    byte[] readBytes(int length)
        throws IOException {

        byte[] data = new byte[length];

        int position = 0;

        while (position < length) {

            int n = input.read(
                data,
                position,
                length - position
            );

            if (n < 0) {
                throw new EOFException();
            }

            position += n;
        }

        return data;
    }

    void addMessage(final String text) {

        handler.post(new Runnable() {
            @Override
            public void run() {

                messages.append(text + "\n");

                scroll.fullScroll(
                    View.FOCUS_DOWN
                );
            }
        });
    }

    void setStatus(final String text) {

        handler.post(new Runnable() {
            @Override
            public void run() {

                status.setText(text);
            }
        });
    }

    void disconnect() {

        running = false;
        connected = false;

        try {
            if (socket != null) {
                socket.close();
            }
        } catch (Exception e) {
        }
    }

    @Override
    protected void onDestroy() {

        disconnect();
        super.onDestroy();
    }
}
