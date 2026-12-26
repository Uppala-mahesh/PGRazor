package dev.pgrazor;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONObject;

/** The latest multi-account raid run, independent of process log rotation. One bounded file
 * per account slot. No trainer names, account IDs, target coordinates or session tokens. */
final class RaidRunLog {
    private static final int MAX_BYTES = 64 * 1024;
    private final File directory;
    private final String header;
    private final int count;
    private final boolean[] verified;
    private String previous = "";
    private int previousSlot = -1;

    RaidRunLog(File directory, long started, int count) {
        this.directory = directory;
        this.count = Math.min(count, AccountProfileStore.MAX_PROFILES);
        verified = new boolean[this.count];
        header = "Multi-account Auto-Raid started at " + started + " (epoch ms), accounts " + count + "\n";
    }

    private File file(int slot) { return new File(directory, "multi-raid-" + (slot + 1) + ".log"); }

    synchronized void event(int slot, JSONObject event) {
        String phase = event.optString("phase", "");
        StringBuilder line = new StringBuilder(phase);
        for (String key : new String[]{"outcome", "completed", "throw", "status", "bonusBallsRemaining", "selected"}) {
            String value = event.optString(key, "");
            if (!value.isEmpty()) line.append(' ').append(key).append('=').append(value);
        }
        if ("error".equals(phase) || "stopped".equals(phase) || "done".equals(phase) || "catching".equals(phase))
            line.append(' ').append(event.optString("message", ""));
        // Skip repeated status heartbeats while waiting for a lobby, battle or UI.
        String detail = line.toString();
        if (slot != previousSlot || !detail.equals(previous)) append(slot, detail);
        previousSlot = slot;
        previous = detail;
    }

    synchronized void append(int slot, String detail) {
        if (slot < 0 || slot >= count) return;
        if (detail.length() > 1024) detail = detail.substring(0, 1024);
        File file = file(slot);
        try {
            byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
            if (!verified[slot] || file.length() < headerBytes.length) {
                if (!matches(file, headerBytes)) write(file, false, headerBytes);
                verified[slot] = true;
            }
            byte[] line = (System.currentTimeMillis() + " " + detail + "\n").getBytes(StandardCharsets.UTF_8);
            if (file.length() + line.length > MAX_BYTES) {
                // Keep the most recent complete lines, including the eventual terminal state.
                byte[] data = readAll(file);
                byte[] tail = Arrays.copyOfRange(data, data.length - MAX_BYTES / 2, data.length);
                int offset = 0;
                while (offset < tail.length && tail[offset++] != '\n') {}
                byte[] marker = (header + "[earlier events trimmed]\n").getBytes(StandardCharsets.UTF_8);
                ByteArrayOutputStream trimmed = new ByteArrayOutputStream(marker.length + tail.length - offset + line.length);
                trimmed.write(marker, 0, marker.length);
                trimmed.write(tail, offset, tail.length - offset);
                trimmed.write(line, 0, line.length);
                write(file, false, trimmed.toByteArray());
            } else {
                write(file, true, line);
            }
        } catch (IOException | SecurityException ignored) {
            // Logging must never interrupt a raid or account switch.
        }
    }

    private static boolean matches(File file, byte[] header) throws IOException {
        if (file.length() < header.length) return false;
        byte[] prefix = new byte[header.length];
        try (InputStream input = new FileInputStream(file)) {
            int read = 0;
            while (read < prefix.length) {
                int n = input.read(prefix, read, prefix.length - read);
                if (n < 0) return false;
                read += n;
            }
        }
        return Arrays.equals(prefix, header);
    }

    private static void write(File file, boolean append, byte[] data) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file, append)) {
            out.write(data);
        }
    }

    private static byte[] readAll(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(file.length(), MAX_BYTES));
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }

    // Release the log lock before writing to a potentially slow document provider.
    private synchronized byte[] snapshot(int slot) {
        try {
            File file = file(slot);
            if (file.length() > MAX_BYTES) return null;
            byte[] data = readAll(file);
            return matches(data) ? data : null;
        } catch (IOException | SecurityException unavailable) {
            return null; // An unvisited or unreadable slot must not prevent the main export.
        }
    }

    private boolean matches(byte[] data) {
        byte[] headerBytes = header.getBytes(StandardCharsets.UTF_8);
        return data.length >= headerBytes.length &&
                Arrays.equals(data, 0, headerBytes.length, headerBytes, 0, headerBytes.length);
    }

    void addTo(ZipOutputStream zip) throws IOException {
        for (int i = 0; i < count; i++) {
            byte[] data = snapshot(i);
            if (data == null) continue;
            zip.putNextEntry(new ZipEntry("multi-raid/account-" + (i + 1) + ".txt"));
            zip.write(data);
            zip.closeEntry();
        }
    }
}
