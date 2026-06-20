package com.ramprivateroom;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.crypto.spec.IvParameterSpec;

public class MainActivity extends Activity {
    static final int PICK_FILE = 44;
    static final int MAX_FRAME = 80 * 1024 * 1024;
    static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    static final BigInteger A24 = BigInteger.valueOf(121665);

    LinearLayout messagesView;
    ScrollView scroll;
    EditText roomKeyInput;
    EditText hostInput;
    EditText portInput;
    EditText tokenLimitInput;
    EditText ramLimitInput;
    EditText composer;
    TextView status;
    TextView metrics;

    ServerSocket serverSocket;
    Socket peerSocket;
    SecureChannel channel;
    final List<RamItem> items = new ArrayList<>();
    int totalTokens = 0;
    int totalBytes = 0;
    final SecureRandom random = new SecureRandom();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        addSystem("Start a room on one phone. On the second phone, enter the first phone IP, port, and same shared room account, then Join.");
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(14), dp(14), dp(10));
        root.setBackgroundColor(Color.rgb(16, 20, 24));
        setContentView(root);

        TextView title = label("RAM Private Room", 24, "#ffffff", true);
        root.addView(title);
        root.addView(label("Android peer chat. No browser. RAM-only chat buffer.", 13, "#9aa8b5", false));

        status = label("Not connected", 14, "#82e6b1", true);
        status.setPadding(0, dp(10), 0, dp(8));
        root.addView(status);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setBackgroundColor(Color.rgb(23, 29, 35));
        grid.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(grid, new LinearLayout.LayoutParams(-1, -2));

        roomKeyInput = input(randomRoomKey(), false);
        hostInput = input(localIp(), false);
        portInput = input("45555", true);
        tokenLimitInput = input(String.valueOf(defaultTokenLimit()), true);
        ramLimitInput = input(String.valueOf(defaultRamLimitMb()), true);

        grid.addView(label("Shared room account", 12, "#c6d0d8", false));
        grid.addView(roomKeyInput);
        grid.addView(label("Peer IP / your host IP", 12, "#c6d0d8", false));
        grid.addView(hostInput);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(portInput, new LinearLayout.LayoutParams(0, -2, 1));
        Button newKey = button("New Key", "#27313b");
        newKey.setOnClickListener(v -> roomKeyInput.setText(randomRoomKey()));
        row.addView(newKey, new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(label("Port", 12, "#c6d0d8", false));
        grid.addView(row);

        LinearLayout connectRow = new LinearLayout(this);
        connectRow.setOrientation(LinearLayout.HORIZONTAL);
        Button host = button("Host", "#2c7be5");
        Button join = button("Join", "#2c7be5");
        host.setOnClickListener(v -> hostRoom());
        join.setOnClickListener(v -> joinRoom());
        connectRow.addView(host, new LinearLayout.LayoutParams(0, -2, 1));
        connectRow.addView(join, new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(connectRow);

        LinearLayout limits = new LinearLayout(this);
        limits.setOrientation(LinearLayout.HORIZONTAL);
        limits.addView(tokenLimitInput, new LinearLayout.LayoutParams(0, -2, 1));
        limits.addView(ramLimitInput, new LinearLayout.LayoutParams(0, -2, 1));
        grid.addView(label("Token limit / RAM MB limit", 12, "#c6d0d8", false));
        grid.addView(limits);

        Button purge = button("Purge RAM Now", "#cc4b5e");
        purge.setOnClickListener(v -> purgeAll(true));
        grid.addView(purge);

        metrics = label("", 12, "#93a1ad", false);
        root.addView(metrics);

        scroll = new ScrollView(this);
        messagesView = new LinearLayout(this);
        messagesView.setOrientation(LinearLayout.VERTICAL);
        messagesView.setPadding(0, dp(10), 0, dp(10));
        scroll.addView(messagesView);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout composerRow = new LinearLayout(this);
        composerRow.setOrientation(LinearLayout.HORIZONTAL);
        composer = input("", false);
        composer.setHint("Type a message");
        composer.setMinLines(2);
        composer.setGravity(Gravity.TOP);
        Button attach = button("Attach", "#27313b");
        Button send = button("Send", "#2c7be5");
        attach.setOnClickListener(v -> chooseFile());
        send.setOnClickListener(v -> sendText());
        composerRow.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        composerRow.addView(attach);
        composerRow.addView(send);
        root.addView(composerRow);
        updateMetrics();
    }

    TextView label(String text, int sp, String color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(Color.parseColor(color));
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    EditText input(String text, boolean number) {
        EditText input = new EditText(this);
        input.setText(text);
        input.setSingleLine(false);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(130, 145, 158));
        input.setBackgroundColor(Color.rgb(13, 17, 22));
        input.setPadding(dp(10), dp(8), dp(10), dp(8));
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        return input;
    }

    Button button(String text, String color) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor(color));
        return b;
    }

    int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    int defaultTokenLimit() {
        return 4000;
    }

    int defaultRamLimitMb() {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
        long mb = info.totalMem / (1024 * 1024);
        return Math.max(16, Math.min(96, (int) (mb / 80)));
    }

    String randomRoomKey() {
        String[] words = {"amber", "orbit", "velvet", "signal", "river", "nova", "quiet", "pixel", "silver", "lumen", "mint", "cobalt"};
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i > 0) out.append("-");
            out.append(words[random.nextInt(words.length)]);
        }
        out.append("-").append(Integer.toHexString(random.nextInt(0x10000)));
        return out.toString();
    }

    String localIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (java.net.InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) return addr.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    void hostRoom() {
        new Thread(() -> {
            try {
                int port = Integer.parseInt(portInput.getText().toString().trim());
                serverSocket = new ServerSocket(port);
                postSystem("Hosting on " + localIp() + ":" + port + ". Share this IP, port, and room account with one trusted person.");
                Socket socket = serverSocket.accept();
                SecureChannel ch = new SecureChannel(socket, roomKeyInput.getText().toString().trim());
                ch.handshakeHost();
                connected(socket, ch);
                receiveLoop(ch);
            } catch (Exception e) {
                postSystem("Connection stopped: " + e.getMessage());
            }
        }).start();
    }

    void joinRoom() {
        new Thread(() -> {
            try {
                Socket socket = new Socket(hostInput.getText().toString().trim(), Integer.parseInt(portInput.getText().toString().trim()));
                SecureChannel ch = new SecureChannel(socket, roomKeyInput.getText().toString().trim());
                ch.handshakeClient();
                connected(socket, ch);
                receiveLoop(ch);
            } catch (Exception e) {
                postSystem("Connection stopped: " + e.getMessage());
            }
        }).start();
    }

    void connected(Socket socket, SecureChannel ch) {
        runOnUiThread(() -> {
            peerSocket = socket;
            channel = ch;
            status.setText("Encrypted peer connected");
            addSystem("Encrypted room ready.");
        });
    }

    void receiveLoop(SecureChannel ch) throws Exception {
        while (true) {
            JSONObject payload = ch.recvEncrypted();
            runOnUiThread(() -> receivePayload(payload));
        }
    }

    void receivePayload(JSONObject payload) {
        try {
            if ("text".equals(payload.optString("kind"))) {
                String text = payload.optString("text");
                addChat("Peer", text, text.getBytes(StandardCharsets.UTF_8), "#d6f5c7");
            } else if ("file".equals(payload.optString("kind"))) {
                byte[] data = Base64.decode(payload.optString("data"), Base64.NO_WRAP);
                String name = payload.optString("name", "attachment");
                String mime = payload.optString("mime", "application/octet-stream");
                addChat("Peer", "Received attachment: " + name + "\nType: " + mime + "\nSize: " + (data.length / 1024) + " KB\nHeld in RAM only.", data, "#d6f5c7");
            }
        } catch (Exception e) {
            addSystem("Receive failed: " + e.getMessage());
        }
    }

    void sendText() {
        if (channel == null) {
            toast("Connect to a peer first.");
            return;
        }
        String text = composer.getText().toString().trim();
        if (text.isEmpty()) return;
        new Thread(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("kind", "text");
                payload.put("text", text);
                channel.sendEncrypted(payload);
                runOnUiThread(() -> {
                    composer.setText("");
                    addChat("You", text, text.getBytes(StandardCharsets.UTF_8), "#9fd3ff");
                });
            } catch (Exception e) {
                postSystem("Send failed: " + e.getMessage());
            }
        }).start();
    }

    void chooseFile() {
        if (channel == null) {
            toast("Connect to a peer first.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, PICK_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> sendUri(uri)).start();
        }
    }

    void sendUri(Uri uri) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
            byte[] bytes = out.toByteArray();
            int limit = Math.max(1, Integer.parseInt(ramLimitInput.getText().toString().trim())) * 1024 * 1024;
            if (bytes.length > Math.min(limit, 60 * 1024 * 1024)) {
                runOnUiThread(() -> toast("This file is larger than the current RAM budget."));
                return;
            }
            String name = displayName(uri);
            String mime = getContentResolver().getType(uri);
            if (mime == null) mime = "application/octet-stream";
            JSONObject payload = new JSONObject();
            payload.put("kind", "file");
            payload.put("name", name);
            payload.put("mime", mime);
            payload.put("data", Base64.encodeToString(bytes, Base64.NO_WRAP));
            channel.sendEncrypted(payload);
            String text = "Sent attachment: " + name + "\nType: " + mime + "\nSize: " + (bytes.length / 1024) + " KB\nHeld in RAM only.";
            runOnUiThread(() -> addChat("You", text, bytes, "#9fd3ff"));
        } catch (Exception e) {
            postSystem("Attachment failed: " + e.getMessage());
        }
    }

    String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {}
        return "attachment";
    }

    void addSystem(String text) {
        addChat("System", text, text.getBytes(StandardCharsets.UTF_8), "#93a1ad");
    }

    void postSystem(String text) {
        runOnUiThread(() -> addSystem(text));
    }

    void addChat(String who, String text, byte[] data, String color) {
        TextView bubble = label(who + "\n" + text, 15, color, false);
        bubble.setPadding(dp(12), dp(10), dp(12), dp(10));
        bubble.setBackgroundColor(Color.rgb(13, 17, 22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        messagesView.addView(bubble, lp);
        RamItem item = new RamItem(text, data);
        items.add(item);
        totalTokens += item.tokens;
        totalBytes += item.bytes;
        pruneIfNeeded();
        updateMetrics();
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    int estimateTokens(String text) {
        return Math.max(1, (text.length() + 3) / 4);
    }

    void pruneIfNeeded() {
        int tokenLimit = Math.max(100, parseOr(tokenLimitInput, 4000));
        int byteLimit = Math.max(1, parseOr(ramLimitInput, 32)) * 1024 * 1024;
        int removed = 0;
        while (!items.isEmpty() && (totalTokens > tokenLimit || totalBytes > byteLimit)) {
            RamItem old = items.remove(0);
            totalTokens -= old.tokens;
            totalBytes -= old.bytes;
            old.wipe();
            if (messagesView.getChildCount() > 0) messagesView.removeViewAt(0);
            removed++;
        }
        if (removed > 0) {
            TextView note = label("System\nAuto-deleted " + removed + " oldest item(s) from RAM after crossing the configured limit.", 14, "#cc8791", false);
            note.setPadding(dp(12), dp(10), dp(12), dp(10));
            messagesView.addView(note);
        }
    }

    void purgeAll(boolean announce) {
        for (RamItem item : items) item.wipe();
        items.clear();
        totalTokens = 0;
        totalBytes = 0;
        messagesView.removeAllViews();
        updateMetrics();
        if (announce) addSystem("RAM chat buffer purged.");
    }

    int parseOr(EditText input, int fallback) {
        try {
            return Integer.parseInt(input.getText().toString().trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }

    void updateMetrics() {
        metrics.setText("In RAM: " + items.size() + " items | ~" + totalTokens + " tokens | ~" + (totalBytes / (1024 * 1024.0)) + " MB");
    }

    void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        purgeAll(false);
        try { if (peerSocket != null) peerSocket.close(); } catch (Exception ignored) {}
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }

    class RamItem {
        String text;
        byte[] data;
        int tokens;
        int bytes;

        RamItem(String text, byte[] data) {
            this.text = text;
            this.data = data;
            this.tokens = estimateTokens(text);
            this.bytes = text.length() + (data == null ? 0 : data.length);
        }

        void wipe() {
            text = "";
            if (data != null) {
                for (int i = 0; i < data.length; i++) data[i] = 0;
            }
            data = null;
        }
    }

    static class SecureChannel {
        final Socket socket;
        final String roomKey;
        final DataInputStream in;
        final DataOutputStream out;
        byte[] sendKey;
        byte[] recvKey;
        long sendCounter = 0;
        final HashSet<Long> seen = new HashSet<>();
        final SecureRandom random = new SecureRandom();

        SecureChannel(Socket socket, String roomKey) throws Exception {
            this.socket = socket;
            this.roomKey = roomKey;
            this.in = new DataInputStream(socket.getInputStream());
            this.out = new DataOutputStream(socket.getOutputStream());
        }

        void handshakeHost() throws Exception {
            JSONObject hello = recvFrame();
            String expected = hex(sha256(roomKey.getBytes(StandardCharsets.UTF_8))).substring(0, 32);
            if (!expected.equals(hello.optString("room"))) {
                JSONObject fail = new JSONObject();
                fail.put("ok", false);
                fail.put("error", "Room key rejected");
                sendFrame(fail);
                throw new SecurityException("Room key rejected");
            }
            byte[] privateKey = new byte[32];
            random.nextBytes(privateKey);
            byte[] publicKey = x25519(privateKey, basePoint());
            byte[] peerPublic = Base64.decode(hello.getString("pub"), Base64.NO_WRAP);
            JSONObject reply = new JSONObject();
            reply.put("ok", true);
            reply.put("pub", Base64.encodeToString(publicKey, Base64.NO_WRAP));
            sendFrame(reply);
            finishKeys(x25519(privateKey, peerPublic), true);
        }

        void handshakeClient() throws Exception {
            byte[] privateKey = new byte[32];
            random.nextBytes(privateKey);
            byte[] publicKey = x25519(privateKey, basePoint());
            JSONObject hello = new JSONObject();
            hello.put("room", hex(sha256(roomKey.getBytes(StandardCharsets.UTF_8))).substring(0, 32));
            hello.put("pub", Base64.encodeToString(publicKey, Base64.NO_WRAP));
            sendFrame(hello);
            JSONObject reply = recvFrame();
            if (!reply.optBoolean("ok")) throw new SecurityException(reply.optString("error", "Room key rejected"));
            finishKeys(x25519(privateKey, Base64.decode(reply.getString("pub"), Base64.NO_WRAP)), false);
        }

        void finishKeys(byte[] shared, boolean host) throws Exception {
            byte[] salt = sha256(("ram-private-room|" + roomKey).getBytes(StandardCharsets.UTF_8));
            byte[] hostToClient = hkdf(shared, salt, "host-to-client".getBytes(StandardCharsets.UTF_8), 32);
            byte[] clientToHost = hkdf(shared, salt, "client-to-host".getBytes(StandardCharsets.UTF_8), 32);
            sendKey = host ? hostToClient : clientToHost;
            recvKey = host ? clientToHost : hostToClient;
        }

        synchronized void sendEncrypted(JSONObject payload) throws Exception {
            byte[] raw = payload.toString().getBytes(StandardCharsets.UTF_8);
            sendCounter++;
            byte[] nonce = nonce(sendCounter);
            Cipher cipher = Cipher.getInstance("ChaCha20-Poly1305/None/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(sendKey, "ChaCha20"), new IvParameterSpec(nonce));
            byte[] box = cipher.doFinal(raw);
            JSONObject frame = new JSONObject();
            frame.put("n", sendCounter);
            frame.put("box", Base64.encodeToString(box, Base64.NO_WRAP));
            sendFrame(frame);
        }

        JSONObject recvEncrypted() throws Exception {
            JSONObject frame = recvFrame();
            long counter = frame.getLong("n");
            if (seen.contains(counter)) throw new SecurityException("Replayed message");
            seen.add(counter);
            byte[] box = Base64.decode(frame.getString("box"), Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("ChaCha20-Poly1305/None/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(recvKey, "ChaCha20"), new IvParameterSpec(nonce(counter)));
            return new JSONObject(new String(cipher.doFinal(box), StandardCharsets.UTF_8));
        }

        void sendFrame(JSONObject payload) throws Exception {
            byte[] raw = payload.toString().getBytes(StandardCharsets.UTF_8);
            out.writeInt(raw.length);
            out.write(raw);
            out.flush();
        }

        JSONObject recvFrame() throws Exception {
            int size = in.readInt();
            if (size < 0 || size > MAX_FRAME) throw new IllegalArgumentException("Frame too large");
            byte[] raw = new byte[size];
            in.readFully(raw);
            return new JSONObject(new String(raw, StandardCharsets.UTF_8));
        }

        static byte[] nonce(long counter) {
            ByteBuffer buf = ByteBuffer.allocate(12);
            buf.putInt(0);
            buf.putLong(counter);
            return buf.array();
        }
    }

    static byte[] basePoint() {
        byte[] b = new byte[32];
        b[0] = 9;
        return b;
    }

    static byte[] x25519(byte[] scalar, byte[] point) {
        byte[] kBytes = scalar.clone();
        kBytes[0] &= 248;
        kBytes[31] &= 127;
        kBytes[31] |= 64;
        BigInteger k = little(kBytes);
        BigInteger x1 = little(point);
        BigInteger x2 = BigInteger.ONE, z2 = BigInteger.ZERO;
        BigInteger x3 = x1, z3 = BigInteger.ONE;
        int swap = 0;
        for (int t = 254; t >= 0; t--) {
            int kt = k.testBit(t) ? 1 : 0;
            swap ^= kt;
            if (swap != 0) {
                BigInteger tx = x2; x2 = x3; x3 = tx;
                BigInteger tz = z2; z2 = z3; z3 = tz;
            }
            swap = kt;
            BigInteger a = x2.add(z2).mod(P);
            BigInteger aa = a.multiply(a).mod(P);
            BigInteger b = x2.subtract(z2).mod(P);
            BigInteger bb = b.multiply(b).mod(P);
            BigInteger e = aa.subtract(bb).mod(P);
            BigInteger c = x3.add(z3).mod(P);
            BigInteger d = x3.subtract(z3).mod(P);
            BigInteger da = d.multiply(a).mod(P);
            BigInteger cb = c.multiply(b).mod(P);
            x3 = da.add(cb).mod(P).pow(2).mod(P);
            z3 = x1.multiply(da.subtract(cb).mod(P).pow(2).mod(P)).mod(P);
            x2 = aa.multiply(bb).mod(P);
            z2 = e.multiply(aa.add(A24.multiply(e)).mod(P)).mod(P);
        }
        if (swap != 0) {
            BigInteger tx = x2; x2 = x3; x3 = tx;
            BigInteger tz = z2; z2 = z3; z3 = tz;
        }
        return littleBytes(x2.multiply(z2.modInverse(P)).mod(P), 32);
    }

    static BigInteger little(byte[] bytes) {
        byte[] reversed = bytes.clone();
        for (int i = 0; i < reversed.length / 2; i++) {
            byte t = reversed[i];
            reversed[i] = reversed[reversed.length - 1 - i];
            reversed[reversed.length - 1 - i] = t;
        }
        return new BigInteger(1, reversed);
    }

    static byte[] littleBytes(BigInteger value, int size) {
        byte[] big = value.toByteArray();
        byte[] out = new byte[size];
        for (int i = 0; i < size; i++) {
            int src = big.length - 1 - i;
            out[i] = src >= 0 ? big[src] : 0;
        }
        return out;
    }

    static byte[] sha256(byte[] data) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(data);
    }

    static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int length) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        byte[] out = new byte[length];
        byte[] prev = new byte[0];
        int pos = 0;
        int i = 1;
        while (pos < length) {
            mac.init(new SecretKeySpec(prk, "HmacSHA256"));
            mac.update(prev);
            mac.update(info);
            mac.update((byte) i);
            prev = mac.doFinal();
            int copy = Math.min(prev.length, length - pos);
            System.arraycopy(prev, 0, out, pos, copy);
            pos += copy;
            i++;
        }
        return out;
    }

    static String hex(byte[] data) {
        StringBuilder sb = new StringBuilder();
        for (byte b : data) sb.append(String.format("%02x", b & 255));
        return sb.toString();
    }
}
