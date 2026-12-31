package ru.kupolradar;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Данные радаров по их позиции: найденные купола (у каждого радара свои), стазис и
 * непросмотренный результат. Они переживают поломку и повторную установку панели.
 */
public class RadarData extends SavedData {
    private final Map<String, Map<String, DomeRecord>> domes = new LinkedHashMap<>();
    private final Map<String, Long> stasisUntil = new HashMap<>();
    /** Пустой тег означает "ничего не найдено". */
    private final Map<String, CompoundTag> reports = new HashMap<>();

    private boolean citySearch;

    public static RadarData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(RadarData::new, RadarData::load), KupolRadar.ID);
    }

    public boolean citySearch() {
        return citySearch;
    }

    public void setCitySearch(boolean enabled) {
        citySearch = enabled;
        setDirty();
    }

    /** Находил ли этот радар структуру с таким id. */
    public boolean hasFound(String radar, String structure) {
        return domes.getOrDefault(radar, Map.of()).values().stream()
                .anyMatch(record -> record.structure().equals(structure));
    }

    public boolean isKnown(String radar, String key) {
        return domes.getOrDefault(radar, Map.of()).containsKey(key);
    }

    public void add(String radar, DomeRecord record) {
        domes.computeIfAbsent(radar, k -> new LinkedHashMap<>()).put(record.key(), record);
        setDirty();
    }

    /** Новые записи первыми. */
    public List<DomeRecord> newestFirst(String radar) {
        List<DomeRecord> list = new ArrayList<>(domes.getOrDefault(radar, Map.of()).values());
        java.util.Collections.reverse(list);
        return list;
    }

    public long stasisUntil(String radar) {
        return stasisUntil.getOrDefault(radar, 0L);
    }

    public void startStasis(String radar, long until) {
        stasisUntil.put(radar, until);
        setDirty();
    }

    public CompoundTag report(String radar) {
        return reports.get(radar);
    }

    public void setReport(String radar, DomeRecord record) {
        reports.put(radar, record == null ? new CompoundTag() : record.save());
        setDirty();
    }

    public void clearReport(String radar) {
        reports.remove(radar);
        setDirty();
    }

    private static RadarData load(CompoundTag tag, HolderLookup.Provider registries) {
        RadarData data = new RadarData();
        data.citySearch = tag.getBoolean("citySearch");
        CompoundTag radars = tag.getCompound("radars");
        for (String radar : radars.getAllKeys()) {
            ListTag list = radars.getList(radar, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                data.add(radar, DomeRecord.load(list.getCompound(i)));
            }
        }
        CompoundTag stasis = tag.getCompound("stasis");
        for (String key : stasis.getAllKeys()) {
            data.stasisUntil.put(key, stasis.getLong(key));
        }
        CompoundTag reports = tag.getCompound("reports");
        for (String key : reports.getAllKeys()) {
            data.reports.put(key, reports.getCompound(key));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag radars = new CompoundTag();
        domes.forEach((radar, records) -> {
            ListTag list = new ListTag();
            records.values().forEach(record -> list.add(record.save()));
            radars.put(radar, list);
        });
        tag.put("radars", radars);
        tag.putBoolean("citySearch", citySearch);
        CompoundTag stasis = new CompoundTag();
        stasisUntil.forEach(stasis::putLong);
        tag.put("stasis", stasis);
        CompoundTag pending = new CompoundTag();
        reports.forEach(pending::put);
        tag.put("reports", pending);
        return tag;
    }
}
