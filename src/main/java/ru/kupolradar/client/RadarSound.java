package ru.kupolradar.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import ru.kupolradar.KupolRadar;
import ru.kupolradar.PanelScreen;
import ru.kupolradar.RadarPanelBlock;

import java.util.HashMap;
import java.util.Map;

/** Зацикленный звук, пока радар ведёт поиск. */
public class RadarSound extends AbstractTickableSoundInstance {
    private static final float VOLUME = 0.7F;
    private static final Map<BlockPos, RadarSound> PLAYING = new HashMap<>();

    private final Level level;
    private final BlockPos pos;

    private RadarSound(Level level, BlockPos pos) {
        super(KupolRadar.RADAR_LOOP.get(), SoundSource.BLOCKS, SoundInstance.createUnseededRandom());
        this.level = level;
        this.pos = pos.immutable();
        this.looping = true;
        this.delay = 0;
        this.volume = VOLUME;
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 0.5;
        this.z = pos.getZ() + 0.5;
    }

    private static boolean searching(BlockState state) {
        return state.getBlock() instanceof RadarPanelBlock
                && state.getValue(RadarPanelBlock.SCREEN) == PanelScreen.SEARCHING;
    }

    /** Вызывается каждый клиентский тик для каждой панели. */
    public static void tick(Level level, BlockPos pos, BlockState state) {
        if (!searching(state) || level.getGameTime() % 10 != 0) {
            return;
        }
        RadarSound sound = PLAYING.get(pos);
        if (sound == null || sound.level != level || sound.isStopped()
                || !Minecraft.getInstance().getSoundManager().isActive(sound)) {
            sound = new RadarSound(level, pos);
            PLAYING.put(sound.pos, sound);
            Minecraft.getInstance().getSoundManager().play(sound);
        }
    }

    @Override
    public void tick() {
        if (Minecraft.getInstance().level != level || !searching(level.getBlockState(pos))) {
            stop();
            PLAYING.remove(pos, this);
        }
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }
}
