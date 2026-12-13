package me.ixcloves.flowvoice;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Text {
    private static final Pattern PART = Pattern.compile("(\\d{1,6})(mo|y|w|d|h|m|s)");

    /** Returns milliseconds, -1 for permanent, or 0 if invalid. */
    static long parse(String input) {
        String s = input.toLowerCase(Locale.ROOT);
        if (s.equals("perm") || s.equals("permanent")) return -1;
        Matcher m = PART.matcher(s);
        long total = 0;
        int end = 0;
        while (m.find() && m.start() == end) {
            long n = Long.parseLong(m.group(1));
            long unit = switch (m.group(2)) {
                case "y" -> 31_536_000L;
                case "mo" -> 2_592_000L;
                case "w" -> 604_800L;
                case "d" -> 86_400L;
                case "h" -> 3_600L;
                case "m" -> 60L;
                default -> 1L;
            };
            total += n * unit * 1000;
            end = m.end();
        }
        return end == s.length() ? total : 0;
    }

    static String duration(long millis) {
        long s = (millis + 999) / 1000;
        long d = s / 86400, h = s % 86400 / 3600, m = s % 3600 / 60;
        StringBuilder out = new StringBuilder();
        if (d > 0) out.append(d).append("d ");
        if (h > 0) out.append(h).append("h ");
        if (m > 0) out.append(m).append("m ");
        if (out.isEmpty() || (d == 0 && h == 0 && s % 60 > 0)) out.append(s % 60).append("s");
        return out.toString().trim();
    }
}
