package ru.kupolradar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Поиск ближайшего ещё не найденного купола, по одному чанку за шаг,
 * чтобы не вешать сервер.
 */
public class DomeSearch {
    public static final TagKey<Structure> DOMES = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(KupolRadar.ID, "domes"));
    public static final TagKey<Structure> CITY = TagKey.create(Registries.STRUCTURE,
            ResourceLocation.fromNamespaceAndPath(KupolRadar.ID, "city"));
    public static final String CITY_ID = "ocean_world:kupolgorod";

    /** Радиус поиска в ячейках сетки структур. */
    private static final int MAX_REGIONS = 15;
    /** Сколько чанков максимум проверяется за один поиск. */
    private static final int MAX_CHECKS = 1500;

    private record Candidate(ChunkPos chunk, List<Holder<Structure>> structures, double distance) {
    }

    private final TagKey<Structure> target;
    private final List<Candidate> candidates = new ArrayList<>();
    private int next;
    private int checks;
    private DomeRecord result;

    public DomeSearch(ServerLevel level, BlockPos origin, TagKey<Structure> target) {
        this.target = target;
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        state.ensureStructuresGenerated();

        Map<StructurePlacement, List<Holder<Structure>>> placements = new LinkedHashMap<>();
        var tag = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(target);
        if (tag.isPresent()) {
            HolderSet.Named<Structure> domes = tag.get();
            for (Holder<Structure> structure : domes) {
                for (StructurePlacement placement : state.getPlacementsForStructure(structure)) {
                    placements.computeIfAbsent(placement, p -> new ArrayList<>()).add(structure);
                }
            }
        }

        ChunkPos center = new ChunkPos(origin);
        placements.forEach((placement, structures) -> {
            if (placement instanceof RandomSpreadStructurePlacement spread) {
                int spacing = spread.spacing();
                for (int dx = -MAX_REGIONS; dx <= MAX_REGIONS; dx++) {
                    for (int dz = -MAX_REGIONS; dz <= MAX_REGIONS; dz++) {
                        ChunkPos chunk = spread.getPotentialStructureChunk(state.getLevelSeed(),
                                center.x + dx * spacing, center.z + dz * spacing);
                        addCandidate(state, placement, chunk, structures, origin);
                    }
                }
            } else if (placement instanceof ConcentricRingsStructurePlacement rings) {
                List<ChunkPos> positions = state.getRingPositionsFor(rings);
                if (positions != null) {
                    positions.forEach(chunk -> addCandidate(state, placement, chunk, structures, origin));
                }
            }
        });
        candidates.sort(Comparator.comparingDouble(Candidate::distance));
    }

    private void addCandidate(ChunkGeneratorStructureState state, StructurePlacement placement, ChunkPos chunk,
                              List<Holder<Structure>> structures, BlockPos origin) {
        if (placement.isStructureChunk(state, chunk.x, chunk.z)) {
            double dx = chunk.getMiddleBlockX() - origin.getX();
            double dz = chunk.getMiddleBlockZ() - origin.getZ();
            candidates.add(new Candidate(chunk, structures, dx * dx + dz * dz));
        }
    }

    public TagKey<Structure> target() {
        return target;
    }

    /** false, если в этом измерении таких структур нет. */
    public boolean hasCandidates() {
        return !candidates.isEmpty();
    }

    public boolean finished() {
        return result != null || next >= candidates.size() || checks >= MAX_CHECKS;
    }

    /** null, если ничего не найдено. */
    public DomeRecord result() {
        return result;
    }

    public void step(ServerLevel level, RadarData data, String radar) {
        if (finished()) {
            return;
        }
        Candidate candidate = candidates.get(next++);
        checks++;
        ChunkAccess chunk = level.getChunk(candidate.chunk().x, candidate.chunk().z, ChunkStatus.STRUCTURE_STARTS);
        for (Holder<Structure> holder : candidate.structures()) {
            StructureStart start = level.structureManager()
                    .getStartForStructure(SectionPos.bottomOf(chunk), holder.value(), chunk);
            if (start == null || !start.isValid() || holder.unwrapKey().isEmpty()) {
                continue;
            }
            DomeRecord record = describe(level, holder.unwrapKey().get().location(), candidate.chunk(), start);
            if (!data.isKnown(radar, record.key())) {
                result = record;
                return;
            }
        }
    }

    /**
     * Габариты самого купола (без опоры под ним), измеренные по nbt датапака:
     * ширина, высота, длина, высота низа купола в шаблоне, ширина шаблона.
     */
    private static int[] shape(String name) {
        return switch (name) {
            case "smallkupol1" -> new int[]{20, 12, 33, 104, 22};
            case "smallkupol2", "smallkupol3", "smallkupol4" -> new int[]{20, 12, 31, 104, 22};
            case "midkupol1" -> new int[]{46, 26, 59, 104, 48};
            case "midkupol2", "midkupol3" -> new int[]{46, 26, 57, 104, 48};
            case "midkupol4" -> new int[]{46, 25, 57, 104, 48};
            case "bigkupol1" -> new int[]{80, 44, 93, 104, 82};
            case "bigkupol2", "bigkupol3" -> new int[]{80, 44, 91, 104, 82};
            case "bigkupol4" -> new int[]{80, 36, 91, 104, 82};
            case "kupolgorod" -> new int[]{130, 71, 142, 0, 132};
            default -> null;
        };
    }

    private static DomeRecord describe(ServerLevel level, ResourceLocation id, ChunkPos chunk, StructureStart start) {
        BoundingBox box = start.getPieces().get(0).getBoundingBox();
        int[] shape = shape(id.getPath().replaceAll("_up\\d+$", ""));
        int width = box.getXSpan();
        int height = box.getYSpan();
        int length = box.getZSpan();
        int y = box.minY();
        if (shape != null) {
            boolean rotated = box.getXSpan() != shape[4];
            width = rotated ? shape[2] : shape[0];
            height = shape[1];
            length = rotated ? shape[0] : shape[2];
            y += shape[3];
        }
        BlockPos middle = box.getCenter();
        return new DomeRecord(level.dimension().location().toString(), id.toString(), chunk.x, chunk.z,
                middle.getX(), y, middle.getZ(), width, height, length);
    }
}
