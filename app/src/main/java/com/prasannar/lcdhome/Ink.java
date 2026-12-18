package com.prasannar.lcdhome;

/** The only drawing surface the UI knows. Units are 1/384 of the screen width. */
interface Ink {
    int MONO = 0, BOLD = 1, PIXEL = 2, DOTS = 3;

    /** Screen pixels in one unit. */
    float unit();

    void fill(int argb, float x, float y, float w, float h);

    void text(String s, float x, float baseline, int font, float size, int argb);

    float width(String s, int font, float size);

    /** Thin LCD lines over an area: one unit thick, one every three units. */
    void lines(int argb, float x, float y, float w, float h);

    /** The photo chosen for the lock screen, cut to fill this area. */
    void photo(float x, float y, float w, float h);

    void clip(float x, float y, float w, float h);

    void unclip();
}
