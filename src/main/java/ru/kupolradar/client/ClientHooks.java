package ru.kupolradar.client;

import net.minecraft.client.Minecraft;
import ru.kupolradar.Net;

public final class ClientHooks {
    private ClientHooks() {
    }

    public static void handle(Net.State state) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof RadarScreen screen && screen.pos().equals(state.pos())) {
            screen.update(state);
        } else if (state.open()) {
            minecraft.setScreen(new RadarScreen(state));
        }
    }
}
