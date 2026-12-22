package com.prasannar.lcdhome;

import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Login codes in messages, and the setup file. Plain Java. */
final class Words {
    private Words() {}

    // ------------------------------------------------------------ login codes

    private static final Pattern ABOUT = Pattern.compile("\\b(otp|one[- ]time|code|passcode|password|verification|pin)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITS = Pattern.compile("(?<![\\w.,:/*+#-])(?:[A-Z]{1,3}-)?(\\d{3}[ -]\\d{3}|\\d{4,8})(?![\\w/%*]|[.,:-]\\d)");
    /** What stands before a number that is money, an account or a phone. */
    private static final Pattern NOT = Pattern.compile(
            "(rs\\.?|inr|usd|\\$|\u20b9|a/c|ac|acct|account|card|ending|ending with|ending in|no\\.?|number|call|on|pin ?code|ref|order|id|till|until|by|of)\\s*[:#-]?\\s*(no\\.?)?\\s*$",
            Pattern.CASE_INSENSITIVE);

    /** The login code in a message, digits only, or null when there is none. */
    static String code(String text) {
        if (text == null || text.length() > 2000) return null;
        Matcher about = ABOUT.matcher(text);
        String best = null;
        int near = Integer.MAX_VALUE;
        Matcher d = DIGITS.matcher(text);
        while (d.find()) {
            String before = text.substring(Math.max(0, d.start() - 24), d.start());
            if (NOT.matcher(before).find()) continue;
            about.reset();
            while (about.find()) {
                int gap = about.start() > d.end() ? about.start() - d.end() : Math.max(0, d.start() - about.end());
                if (gap < near && gap < 80) {
                    near = gap;
                    best = d.group(1).replaceAll("\\D", "");
                }
            }
        }
        return best;
    }

    /** 482913 is easier to read as 482 913. */
    static String spaced(String code) {
        return code.length() == 6 ? code.substring(0, 3) + " " + code.substring(3) : code;
    }

    // ------------------------------------------------------------ the setup file

    private static final String HEAD = "LCD Home setup 1";
    /** What the file may hold. Numbers come with their highest value, lists with a star. Anything else could break a page. */
    private static final String[] KNOWN = {"theme 2", "tint 3", "contrast 7", "lines 1", "strip 1", "fade 1", "clicks 1", "dtlock 1", "w.left 6", "w.mid 6", "w.right 6",
            "w.cal 1", "w.wx 1", "w.first 1", "cal.range 1", "cal.allday 1", "range 2", "lock.place 2", "lock.back 1", "lock.lit 1", "lock.wx 1", "lock.cal 1",
            "lock.names 1", "black 1", "kb 2", "grid.cols 5", "grid.size 2", "w.wxsize 1", "al.game 1", "al.social 1", "al.video 1", "al.shop 1",
            "unlocked *", "pins *", "hidden *", "locked *", "names *", "icons *"};

    private static boolean fits(String key, String value) {
        for (String k : KNOWN) {
            if (!k.startsWith(key + " ")) continue;
            String top = k.substring(key.length() + 1);
            return top.equals("*") ? value.length() < 60000 : value.length() == 1 && value.charAt(0) >= '0' && value.charAt(0) <= top.charAt(0);
        }
        return false;
    }

    /** One line for each choice: name, tab, value. */
    static String pack(Map<String, String> m) {
        StringBuilder b = new StringBuilder(HEAD).append('\n');
        for (Map.Entry<String, String> e : new TreeMap<String, String>(m).entrySet()) {
            if (!fits(e.getKey(), e.getValue())) continue;
            b.append(e.getKey()).append('\t').append(e.getValue().replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")).append('\n');
        }
        return b.toString();
    }

    /** Null when the text is not a setup file. */
    static Map<String, String> unpack(String t) {
        if (t == null || !t.startsWith(HEAD)) return null;
        TreeMap<String, String> m = new TreeMap<String, String>();
        for (String l : t.substring(HEAD.length()).split("\r?\n")) {
            int tab = l.indexOf('\t');
            if (tab < 1) continue;
            StringBuilder v = new StringBuilder();
            for (int i = tab + 1; i < l.length(); i++) {
                char c = l.charAt(i);
                if (c != '\\' || i + 1 == l.length()) v.append(c);
                else {
                    c = l.charAt(++i);
                    v.append(c == 'n' ? '\n' : c == 't' ? '\t' : c == 'r' ? '\r' : c);
                }
            }
            if (fits(l.substring(0, tab), v.toString())) m.put(l.substring(0, tab), v.toString());
        }
        return m;
    }
}
