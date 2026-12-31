package ru.kupolradar;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(KupolRadar.ID)
public class KupolRadar {
    public static final String ID = "kupolradar";

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);

    public static final DeferredBlock<RadarPanelBlock> PANEL = BLOCKS.registerBlock("radar_panel",
            RadarPanelBlock::new,
            BlockBehaviour.Properties.of().strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.COPPER));
    public static final DeferredItem<BlockItem> PANEL_ITEM = ITEMS.registerSimpleBlockItem(PANEL);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RadarBlockEntity>> PANEL_ENTITY =
            BLOCK_ENTITIES.register("radar_panel",
                    () -> BlockEntityType.Builder.of(RadarBlockEntity::new, PANEL.get()).build(null));

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> RADAR_LOOP = SOUNDS.register("radar_loop",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(ID, "radar_loop")));

    public KupolRadar(IEventBus modBus) {
        SOUNDS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(Net::register);
        modBus.addListener(this::creativeTab);
        NeoForge.EVENT_BUS.addListener(this::commands);
    }

    /** /kupolradar city [off] - включить или выключить поиск города (для операторов). */
    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("kupolradar")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("city")
                        .executes(context -> setCitySearch(context.getSource(), true))
                        .then(Commands.literal("off")
                                .executes(context -> setCitySearch(context.getSource(), false)))));
    }

    private static int setCitySearch(CommandSourceStack source, boolean enabled) {
        RadarData.get(source.getServer()).setCitySearch(enabled);
        source.sendSuccess(() -> Component.translatable(
                enabled ? "command.kupolradar.city.on" : "command.kupolradar.city.off"), true);
        return 1;
    }

    private void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(PANEL_ITEM.get());
        }
    }
}
