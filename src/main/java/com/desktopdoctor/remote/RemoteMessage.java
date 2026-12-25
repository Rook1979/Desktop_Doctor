package com.desktopdoctor.remote;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One protocol message: a flat string-to-string map with a mandatory "type"
 * field. Serialized as a length-prefixed frame so a reader never has to
 * guess where one message ends. Sizes are capped on read, so a misbehaving
 * peer cannot make the other side allocate unbounded memory.
 */
public final class RemoteMessage {

    static final int MAX_FRAME_BYTES = 32 * 1024 * 1024;
    private static final int MAX_FIELDS = 100_000;

    private final Map<String, String> fields = new LinkedHashMap<>();

    private RemoteMessage(String type) {
        fields.put("type", type);
    }

    public static RemoteMessage of(String type) {
        return new RemoteMessage(type);
    }

    public RemoteMessage put(String key, Object value) {
        fields.put(key, String.valueOf(value));
        return this;
    }

    public String type() {
        return fields.get("type");
    }

    public String get(String key) {
        return fields.getOrDefault(key, "");
    }

    public int getInt(String key, int defaultValue) {
        try {
            return Integer.parseInt(fields.get(key));
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    public boolean getBoolean(String key) {
        return Boolean.parseBoolean(fields.get(key));
    }

    public Map<String, String> fields() {
        return Collections.unmodifiableMap(fields);
    }

    void writeTo(DataOutputStream out) throws IOException {
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        DataOutputStream body = new DataOutputStream(buffer);
        body.writeInt(fields.size());
        for (Map.Entry<String, String> e : fields.entrySet()) {
            writeString(body, e.getKey());
            writeString(body, e.getValue());
        }
        body.flush();
        if (buffer.size() > MAX_FRAME_BYTES) {
            throw new IOException("Message too large: " + buffer.size() + " bytes");
        }
        synchronized (out) {
            out.writeInt(buffer.size());
            buffer.writeTo(out);
            out.flush();
        }
    }

    static RemoteMessage readFrom(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 4 || length > MAX_FRAME_BYTES) {
            throw new IOException("Invalid frame length: " + length);
        }
        byte[] frame = in.readNBytes(length);
        if (frame.length != length) {
            throw new IOException("Connection closed mid-message");
        }
        DataInputStream body = new DataInputStream(new java.io.ByteArrayInputStream(frame));
        int count = body.readInt();
        if (count < 1 || count > MAX_FIELDS) {
            throw new IOException("Invalid field count: " + count);
        }
        Map<String, String> read = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            read.put(readString(body, length), readString(body, length));
        }
        String type = read.get("type");
        if (type == null || type.isEmpty()) {
            throw new IOException("Message without type");
        }
        RemoteMessage message = new RemoteMessage(type);
        message.fields.putAll(read);
        return message;
    }

    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static String readString(DataInputStream in, int frameLength) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > frameLength) {
            throw new IOException("Invalid string length: " + length);
        }
        return new String(in.readNBytes(length), StandardCharsets.UTF_8);
    }
}
