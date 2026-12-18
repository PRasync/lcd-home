package com.prasannar.lcdhome;

import java.util.Locale;

/** Sorts apps into the groups that are locked from the start. Plain Java. */
final class Kinds {
    static final int NONE = 0, GAME = 1, SOCIAL = 2, VIDEO = 3, SHOP = 4;

    private Kinds() {}

    /** People need these at once, whatever group their makers put them in. */
    private static final String[] NEVER = {"whatsapp", "telegram", "securesms", "facebook.orca", "facebook.mlite", "discord", "viber", "skype", "slack",
            ".teams", "linkedin", "zoom", ".meetings", "tachyon", "messaging", "dialer", "contacts", "truecaller", "recorder", "voicenote", "camera", "gallery"};

    private static final String[][] KNOWN = {
            {},
            {"supercell", "dts.freefire", "pubg", "com.king.", "ludo", "roblox", "mojang"},
            {"instagram", "facebook.katana", "facebook.lite", "com.twitter", "reddit", "snapchat", "pinterest", "tumblr", "musically", "quora", "sharechat", "moj",
                    "eterno.shortvideos", "bereal", "mastodon", "bsky"},
            {"android.youtube", "youtube.music", "netflix", "amazonvideo", "amazon.avod", "primevideo", "hotstar", "jio.media", "zee5", "graymatrix", "sonyliv", "twitch",
                    "spotify", "gaana", "wynk", "jiosaavn", "apple.android.music", "disney", "hbo", "mxtech", "crunchyroll", "aha.", "sunnxt", "app.music"},
            {"amazon.mshop", "flipkart", "myntra", "ajio", "meesho", "nykaa", "swiggy", "zomato", "grofers", "blinkit", "zeptoconsumer", "zepto", "bigbasket",
                    "dunzo", "tatacliq", "snapdeal", "ebay", "olx", "aliexpress", "ubercab.eats", "dominos"}};

    /** The group number. The category is what the app says about itself, or -1. */
    static int of(String pkg, int category) {
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String n : NEVER) if (p.contains(n)) return NONE;
        for (int i = 1; i < KNOWN.length; i++) for (String k : KNOWN[i]) if (p.contains(k)) return i;
        // Android's own numbers: 0 game, 1 audio, 2 video, 4 social.
        return category == 0 ? GAME : category == 1 || category == 2 ? VIDEO : category == 4 ? SOCIAL : NONE;
    }
}
