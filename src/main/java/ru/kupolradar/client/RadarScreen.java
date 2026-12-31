package ru.kupolradar.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.kupolradar.DomeRecord;
import ru.kupolradar.Net;
import ru.kupolradar.Stage;

public class RadarScreen extends Screen {
    private static final int WIDTH = 300;
    private static final int HEIGHT = 220;
    private static final int ROWS = 5;
    private static final int ROW_HEIGHT = 22;

    private Net.State state;
    /** Свежий результат держим на экране, пока окно не закроют. */
    private boolean showLatest;
    private DomeRecord latest;
    private int ticksLeft;
    private int age;
    private int scroll;

    public RadarScreen(Net.State state) {
        super(Component.translatable("gui.kupolradar.title"));
        update(state);
    }

    public BlockPos pos() {
        return state.pos();
    }

    public void update(Net.State update) {
        state = update;
        ticksLeft = update.ticksLeft();
        if (update.viewedNow()) {
            showLatest = true;
            latest = update.latest();
            scroll = 0;
        }
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("gui.kupolradar.copy"), button -> {
            DomeRecord record = latest != null ? latest
                    : state.records().isEmpty() ? null : state.records().get(0);
            if (record != null) {
                minecraft.keyboardHandler.setClipboard(record.x() + " " + record.y() + " " + record.z());
            }
        }).bounds(left() + 8, top() + HEIGHT - 26, 180, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left() + WIDTH - 88, top() + HEIGHT - 26, 80, 20).build());
    }

    @Override
    public void tick() {
        if (ticksLeft > 0) {
            ticksLeft--;
        }
        if (++age % 20 == 0) {
            PacketDistributor.sendToServer(new Net.Refresh(state.pos()));
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, state.records().size() - ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left(), top(), left() + WIDTH, top() + HEIGHT, 0xF0101820);
        graphics.fill(left(), top(), left() + WIDTH, top() + 2, 0xFFD87F5A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left() + 8;
        int y = top() + 8;
        graphics.drawString(font, title, x, y, 0xFFD87F5A, false);

        graphics.drawString(font, status(), x, y + 14, state.stage() == Stage.BROKEN ? 0xFFFF6060 : 0xFF80E0FF, false);

        if (showLatest) {
            if (latest == null) {
                graphics.drawString(font, Component.translatable("gui.kupolradar.nothing"), x, y + 28, 0xFFFFC060, false);
            } else {
                graphics.drawString(font, Component.translatable("gui.kupolradar.new", describe(latest)),
                        x, y + 28, 0xFF80FF80, false);
                graphics.drawString(font, coordinates(latest), x, y + 39, 0xFF80FF80, false);
            }
        }

        int listTop = y + 56;
        graphics.drawString(font, Component.translatable("gui.kupolradar.records", state.records().size()),
                x, listTop, 0xFFFFFFFF, false);
        if (state.records().isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.kupolradar.empty"), x, listTop + 14, 0xFF909090, false);
        }
        for (int row = 0; row < ROWS && scroll + row < state.records().size(); row++) {
            DomeRecord record = state.records().get(scroll + row);
            int rowY = listTop + 14 + row * ROW_HEIGHT;
            int number = state.records().size() - scroll - row;
            graphics.drawString(font, Component.literal(number + ". ").append(describe(record)),
                    x, rowY, 0xFFE0E0E0, false);
            graphics.drawString(font, coordinates(record), x + 14, rowY + 10, 0xFF909090, false);
        }
    }

    private Component status() {
        int seconds = (ticksLeft + 19) / 20;
        String time = String.format("%d:%02d", seconds / 60, seconds % 60);
        return switch (state.stage()) {
            case BROKEN -> Component.translatable("gui.kupolradar.broken");
            case SEARCHING -> ticksLeft > 0 ? Component.translatable("gui.kupolradar.searching", time)
                    : Component.translatable("gui.kupolradar.finishing");
            case STASIS -> Component.translatable("gui.kupolradar.stasis", time);
            case REPORT -> Component.translatable("gui.kupolradar.report");
        };
    }

    private Component describe(DomeRecord record) {
        return Component.translatable("gui.kupolradar.dome",
                Component.translatable("gui.kupolradar.type." + record.type()),
                record.width(), record.height(), record.length());
    }

    private Component coordinates(DomeRecord record) {
        String text = "X " + record.x() + "  Y " + record.y() + "  Z " + record.z();
        if (!record.dimension().equals("minecraft:overworld")) {
            text += "  (" + record.dimension() + ")";
        }
        return Component.literal(text);
    }
}
