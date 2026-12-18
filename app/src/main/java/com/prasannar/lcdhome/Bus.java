package com.prasannar.lcdhome;

import java.util.concurrent.CopyOnWriteArrayList;

/** Tells every open screen that something changed. */
final class Bus {
    private static final CopyOnWriteArrayList<Runnable> ALL = new CopyOnWriteArrayList<Runnable>();

    private Bus() {}

    static void add(Runnable r) {
        ALL.addIfAbsent(r);
    }

    static void remove(Runnable r) {
        ALL.remove(r);
    }

    static void fire() {
        for (Runnable r : ALL) r.run();
    }
}
