package ru.kupolradar;

import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/** Что показывает экран панели. */
public enum PanelScreen implements StringRepresentable {
    OFF,
    SEARCHING,
    FOUND_SMALL,
    FOUND_MID,
    FOUND_BIG;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
