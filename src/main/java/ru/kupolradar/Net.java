package ru.kupolradar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ru.kupolradar.client.ClientHooks;

import java.util.ArrayList;
import java.util.List;

public final class Net {
    private Net() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(State.TYPE, State.CODEC, (payload, context) -> ClientHooks.handle(payload));
        registrar.playToServer(Refresh.TYPE, Refresh.CODEC, Net::refresh);
    }

    private static void refresh(Refresh payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && player.blockPosition().closerThan(payload.pos(), 10)
                && level.isLoaded(payload.pos())
                && level.getBlockEntity(payload.pos()) instanceof RadarBlockEntity radar) {
            radar.show(level, player, false);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(KupolRadar.ID, name));
    }

    /** Сервер -> клиент. */
    public record State(BlockPos pos, boolean open, Stage stage, int ticksLeft, boolean viewedNow,
                        DomeRecord latest, List<DomeRecord> records) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<State> TYPE = Net.type("state");
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
                StreamCodec.of(State::write, State::read);

        private static void write(RegistryFriendlyByteBuf buf, State state) {
            buf.writeBlockPos(state.pos);
            buf.writeBoolean(state.open);
            buf.writeEnum(state.stage);
            buf.writeVarInt(state.ticksLeft);
            buf.writeBoolean(state.viewedNow);
            buf.writeBoolean(state.latest != null);
            if (state.latest != null) {
                state.latest.write(buf);
            }
            buf.writeVarInt(state.records.size());
            for (DomeRecord record : state.records) {
                record.write(buf);
            }
        }

        private static State read(RegistryFriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            boolean open = buf.readBoolean();
            Stage stage = buf.readEnum(Stage.class);
            int ticksLeft = buf.readVarInt();
            boolean viewedNow = buf.readBoolean();
            DomeRecord latest = buf.readBoolean() ? DomeRecord.read(buf) : null;
            int count = buf.readVarInt();
            List<DomeRecord> records = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                records.add(DomeRecord.read(buf));
            }
            return new State(pos, open, stage, ticksLeft, viewedNow, latest, records);
        }

        @Override
        public CustomPacketPayload.Type<State> type() {
            return TYPE;
        }
    }

    /** Клиент -> сервер: обновить открытое окно. */
    public record Refresh(BlockPos pos) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Refresh> TYPE = Net.type("refresh");
        public static final StreamCodec<RegistryFriendlyByteBuf, Refresh> CODEC =
                StreamCodec.of((buf, value) -> buf.writeBlockPos(value.pos), buf -> new Refresh(buf.readBlockPos()));

        @Override
        public CustomPacketPayload.Type<Refresh> type() {
            return TYPE;
        }
    }
}
