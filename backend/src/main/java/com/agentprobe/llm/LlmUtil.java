package com.agentprobe.llm;

final class LlmUtil {
    private LlmUtil() { }

    static int toInt(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    /** Keep error messages short in logs. */
    static String shorten(String s) {
        if (s == null) return "";
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }
}
