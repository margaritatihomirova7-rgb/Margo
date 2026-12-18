package com.isida;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.PersistentState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Хранит по каждому игроку: появлялась ли уже Исида, жива ли она,
 * её уровень/опыт и UUID текущей Исиды (чтобы не было дублей).
 */
public class IsidaSaveData extends PersistentState {

    public static class Record {
        public boolean dead = false;
        public int level = 1;
        public int xp = 0;
        public UUID isidaId = null;
    }

    private final Map<UUID, Record> records = new HashMap<>();

    public Record get(UUID owner) {
        return records.get(owner);
    }

    public Record create(UUID owner) {
        Record record = new Record();
        records.put(owner, record);
        markDirty();
        return record;
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt) {
        NbtCompound players = new NbtCompound();
        for (Map.Entry<UUID, Record> entry : records.entrySet()) {
            Record r = entry.getValue();
            NbtCompound c = new NbtCompound();
            c.putBoolean("dead", r.dead);
            c.putInt("level", r.level);
            c.putInt("xp", r.xp);
            if (r.isidaId != null) {
                c.putUuid("isidaId", r.isidaId);
            }
            players.put(entry.getKey().toString(), c);
        }
        nbt.put("players", players);
        return nbt;
    }

    public static IsidaSaveData fromNbt(NbtCompound nbt) {
        IsidaSaveData data = new IsidaSaveData();
        NbtCompound players = nbt.getCompound("players");
        for (String key : players.getKeys()) {
            NbtCompound c = players.getCompound(key);
            Record r = new Record();
            r.dead = c.getBoolean("dead");
            r.level = Math.max(1, c.getInt("level"));
            r.xp = c.getInt("xp");
            if (c.containsUuid("isidaId")) {
                r.isidaId = c.getUuid("isidaId");
            }
            data.records.put(UUID.fromString(key), r);
        }
        return data;
    }

    public static IsidaSaveData of(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
            .getOrCreate(IsidaSaveData::fromNbt, IsidaSaveData::new, "isida_data");
    }
}
