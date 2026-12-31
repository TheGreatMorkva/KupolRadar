package ru.kupolradar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.PacketDistributor;

public class RadarBlockEntity extends BlockEntity {
    public static final int SEARCH_TICKS = 20 * 120;
    public static final int STASIS_TICKS = 20 * 300;

    private static final TagKey<Block> ANTENNA = tag("radar_antenna");
    private static final TagKey<Block> BASE = tag("radar_base");

    private int progress;
    private DomeSearch search;

    public RadarBlockEntity(BlockPos pos, BlockState state) {
        super(KupolRadar.PANEL_ENTITY.get(), pos, state);
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(KupolRadar.ID, name));
    }

    /** Сверху вниз: громоотвод, громоотвод, панель, медный блок. */
    private boolean assembled() {
        return level != null
                && isAntenna(level.getBlockState(worldPosition.above(2)))
                && isAntenna(level.getBlockState(worldPosition.above()))
                && level.getBlockState(worldPosition.below()).is(BASE);
    }

    private static boolean isAntenna(BlockState state) {
        return state.is(ANTENNA) && (!state.hasProperty(BlockStateProperties.FACING)
                || state.getValue(BlockStateProperties.FACING) == Direction.UP);
    }

    private String radarKey(ServerLevel level) {
        return level.dimension().location() + "|" + worldPosition.asLong();
    }

    private Stage stage(ServerLevel level, RadarData data) {
        String key = radarKey(level);
        // Неразобранный результат и стазис важнее целостности конструкции.
        if (data.report(key) != null) return Stage.REPORT;
        if (!assembled()) return Stage.BROKEN;
        if (level.getGameTime() < data.stasisUntil(key)) return Stage.STASIS;
        return Stage.SEARCHING;
    }

    private void updateScreen(ServerLevel level, RadarData data, Stage stage) {
        PanelScreen screen = switch (stage) {
            case SEARCHING -> PanelScreen.SEARCHING;
            case REPORT -> found(data.report(radarKey(level)));
            case BROKEN, STASIS -> PanelScreen.OFF;
        };
        BlockState state = getBlockState();
        if (state.getValue(RadarPanelBlock.SCREEN) != screen) {
            level.setBlock(worldPosition, state.setValue(RadarPanelBlock.SCREEN, screen), Block.UPDATE_CLIENTS);
        }
    }

    /** Значок по размеру купола; город показывается как большой. */
    private static PanelScreen found(CompoundTag report) {
        if (report.isEmpty()) {
            return PanelScreen.OFF;
        }
        return switch (DomeRecord.load(report).type()) {
            case "small" -> PanelScreen.FOUND_SMALL;
            case "mid" -> PanelScreen.FOUND_MID;
            default -> PanelScreen.FOUND_BIG;
        };
    }

    public void serverTick(ServerLevel level) {
        RadarData data = RadarData.get(level.getServer());
        Stage stage = stage(level, data);
        updateScreen(level, data, stage);
        if (stage != Stage.SEARCHING) {
            if (progress != 0 || search != null) {
                progress = 0;
                search = null;
                setChanged();
            }
            return;
        }
        boolean wantCity = data.citySearch() && !data.hasFound(radarKey(level), DomeSearch.CITY_ID);
        if (search != null && search.target() == DomeSearch.CITY && !wantCity) {
            // Поиск города выключили: начинаем обычный заново.
            search = null;
            progress = 0;
        }
        if (wantCity && (search == null || search.target() != DomeSearch.CITY)) {
            DomeSearch city = new DomeSearch(level, worldPosition, DomeSearch.CITY);
            if (city.hasCandidates()) {
                // Команда прерывает обычный поиск. После перезахода прогресс сохраняется.
                if (search != null) {
                    progress = 0;
                }
                search = city;
            }
        }
        if (search == null) {
            search = new DomeSearch(level, worldPosition, DomeSearch.DOMES);
        }
        search.step(level, data, radarKey(level));
        progress++;
        setChanged();
        if (progress < SEARCH_TICKS || !search.finished()) {
            return;
        }

        DomeRecord found = search.result();
        search = null;
        if (found != null) {
            data.add(radarKey(level), found);
        }
        data.setReport(radarKey(level), found);
        progress = 0;
        announce(level);
    }

    private void announce(ServerLevel level) {
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 1.0F, 0.6F);
        Component message = Component.translatable("message.kupolradar.done",
                worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(worldPosition, 64)) {
                player.sendSystemMessage(message);
            }
        }
    }

    /**
     * Отправляет состояние радара игроку. Если результат ждал просмотра, он
     * считается просмотренным и начинается стазис.
     */
    public void show(ServerLevel level, ServerPlayer player, boolean open) {
        RadarData data = RadarData.get(level.getServer());
        String key = radarKey(level);
        CompoundTag report = data.report(key);
        boolean viewedNow = report != null;
        DomeRecord latest = null;
        if (viewedNow) {
            latest = report.isEmpty() ? null : DomeRecord.load(report);
            data.clearReport(key);
            data.startStasis(key, level.getGameTime() + STASIS_TICKS);
        }

        Stage stage = stage(level, data);
        long left = switch (stage) {
            case SEARCHING -> Math.max(0, SEARCH_TICKS - progress);
            case STASIS -> data.stasisUntil(key) - level.getGameTime();
            default -> 0;
        };
        PacketDistributor.sendToPlayer(player, new Net.State(worldPosition, open, stage, (int) left,
                viewedNow, latest, data.newestFirst(key)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = tag.getInt("progress");
    }
}
