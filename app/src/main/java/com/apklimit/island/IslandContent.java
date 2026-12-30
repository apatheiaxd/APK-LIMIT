package com.apklimit.island;

import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;

/** What the island shows for the app in front. */
public final class IslandContent {
    public static final class Row {
        final String label;
        final String value;
        /** Used share from 0 to 1, or negative for a row without a bar. */
        final float used;

        Row(String label, String value, float used) {
            this.label = label;
            this.value = value;
            this.used = used;
        }
    }

    public String appName = "";
    public Drawable icon;
    public String time = "";
    public String timeCaption = "";
    /** Share of time left, from 0 to 1. */
    public float left = 1f;
    public int accent = 0xFF86EFAC;
    public final List<Row> rows = new ArrayList<>();

    public IslandContent row(String label, String value, float used) {
        rows.add(new Row(label, value, used));
        return this;
    }
}
