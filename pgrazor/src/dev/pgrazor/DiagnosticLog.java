package dev.pgrazor;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads current and legacy log records without decoding or rewriting unrelated bytes. */
final class DiagnosticLog {
    private DiagnosticLog() {}

    // Control.event uses an ISO timestamp, followed by the event kind in brackets.
    private static final Pattern LABEL_RECORD = Pattern.compile(
            "^(?:\\[retained-context\\] )?\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}"
            + "(?:Z|[+-]\\d{2}:\\d{2}) \\[(conceal-username(?:-text)?)\\] ");

    private static final Pattern LEGACY_ON = Pattern.compile("ON \\([A-Za-z0-9]{1,24}\\)");
    private static final Pattern READY_COUNT = Pattern.compile("Conceal username hooks installed \\([0-9]{1,10}\\)");

    // No prefixes or arbitrary error details. Every accepted status is a literal
    // from the diagnostic producer, or a bounded count with no user text.
    private static boolean safeStatus(String detail) {
        return "ON".equals(detail) || "OFF".equals(detail)
                || "Conceal username OFF".equals(detail)
                || "Conceal username unsupported: no text setter hooks available".equals(detail)
                || "Conceal username stopped after an unexpected error".equals(detail)
                || READY_COUNT.matcher(detail).matches();
    }

    static void copy(InputStream source, OutputStream destination) throws IOException {
        copyRecords(new BufferedInputStream(source), destination);
    }

    private static void copyRecords(BufferedInputStream input, OutputStream destination) throws IOException {
        BufferedOutputStream output = new BufferedOutputStream(destination);
        // Covers the longest allowlisted status and retained-context prefix.
        // Never buffer arbitrary-length log records.
        byte[] head = new byte[160];
        int c = input.read();
        while (c != -1) {
            int length = 0;
            while (length < head.length && c != -1 && c != '\n' && c != '\r') {
                head[length++] = (byte)c;
                c = input.read();
            }
            String prefix = new String(head, 0, length, StandardCharsets.ISO_8859_1);
            Matcher event = LABEL_RECORD.matcher(prefix);
            boolean redact = event.find();
            if (redact) {
                output.write(head, 0, event.end());
                String state = "changed";
                boolean complete = c == -1 || c == '\n' || c == '\r';
                if (complete && "conceal-username".equals(event.group(1))) {
                    String detail = prefix.substring(event.end());
                    if (safeStatus(detail)) state = detail;
                    else if (LEGACY_ON.matcher(detail).matches()) state = "ON";
                }
                output.write(state.getBytes(StandardCharsets.US_ASCII));
            } else {
                output.write(head, 0, length);
            }
            while (c != -1 && c != '\n' && c != '\r') {
                if (!redact) output.write(c);
                c = input.read();
            }
            while (c == '\n' || c == '\r') {
                output.write(c);
                c = input.read();
            }
        }
        output.flush();
    }
}
