package app.phantom.core;

import java.util.Locale;

/** Display colour class of a status line. Uses Locale.ROOT so Turkish devices match "I" correctly. */
public enum LogLevel {
    SUCCESS, INFO, WARNING, ERROR, PLAIN;

    public static LogLevel of(String message) {
        String s = message.toLowerCase(Locale.ROOT);
        if (has(s, "gave up")) return ERROR;
        if (has(s, "timed out")) return WARNING;
        if (has(s, "test ok", "link ok", "visible to nearby")) return SUCCESS;
        if (has(s, "retry ")) return INFO;
        if (has(s, "cannot", "failed", "error", "refused", "unavailable")) return ERROR;
        if (has(s, "rejected", "disconnected", "closed", "turned off", "dropped", "confirmation", "permission", "disabled"))
            return WARNING;
        if (has(s, "scanning", "found a peer", "hello", "received")) return INFO;
        return PLAIN;
    }

    private static boolean has(String s, String... words) {
        for (String word : words) if (s.contains(word)) return true;
        return false;
    }
}
