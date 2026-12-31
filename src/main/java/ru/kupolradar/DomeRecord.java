package ru.kupolradar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** Запись о найденном куполе. x/z - центр, y - нижний уровень купола. */
public record DomeRecord(String dimension, String structure, int chunkX, int chunkZ,
                         int x, int y, int z, int width, int height, int length) {

    public String key() {
        return dimension + "|" + structure + "|" + chunkX + "," + chunkZ;
    }

    /** small, mid, big, city или unknown. */
    public String type() {
        String path = structure.substring(structure.indexOf(':') + 1);
        if (path.startsWith("smallkupol")) return "small";
        if (path.startsWith("midkupol")) return "mid";
        if (path.startsWith("bigkupol")) return "big";
        if (path.equals("kupolgorod")) return "city";
        return "unknown";
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("dim", dimension);
        tag.putString("structure", structure);
        tag.putIntArray("data", new int[]{chunkX, chunkZ, x, y, z, width, height, length});
        return tag;
    }

    public static DomeRecord load(CompoundTag tag) {
        int[] d = tag.getIntArray("data");
        return new DomeRecord(tag.getString("dim"), tag.getString("structure"),
                d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7]);
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(dimension);
        buf.writeUtf(structure);
        for (int v : new int[]{chunkX, chunkZ, x, y, z, width, height, length}) {
            buf.writeInt(v);
        }
    }

    public static DomeRecord read(RegistryFriendlyByteBuf buf) {
        return new DomeRecord(buf.readUtf(), buf.readUtf(), buf.readInt(), buf.readInt(), buf.readInt(),
                buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt());
    }
}
