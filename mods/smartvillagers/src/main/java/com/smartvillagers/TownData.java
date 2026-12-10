package com.smartvillagers;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.*;

/** Все города мира (хранятся отдельно для каждого измерения). */
public class TownData extends SavedData {

    public static class Town {
        public BlockPos hall;
        public String name;
        public UUID owner;
        public UUID mayor;
        public int treasury;
        public int level = 1;
        public int population;
        public long lastDay = -1;
        public final List<BlockPos> houses = new ArrayList<>();
        @Nullable public BlockPos buildSite;
        public int buildStep;
        public final Map<UUID, Integer> reputation = new HashMap<>();

        public int rep(UUID p) { return reputation.getOrDefault(p, 0); }
        public void addRep(UUID p, int d) { reputation.put(p, Math.max(-100, Math.min(100, rep(p) + d))); }
        public int beds() { return 3 + houses.size() * 2; }
        public int taxRate() { return level; }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.put("hall", NbtUtils.writeBlockPos(hall));
            t.putString("name", name);
            if (owner != null) t.putUUID("owner", owner);
            if (mayor != null) t.putUUID("mayor", mayor);
            t.putInt("treasury", treasury);
            t.putInt("level", level);
            t.putLong("lastDay", lastDay);
            ListTag hs = new ListTag();
            for (BlockPos h : houses) hs.add(NbtUtils.writeBlockPos(h));
            t.put("houses", hs);
            if (buildSite != null) { t.put("site", NbtUtils.writeBlockPos(buildSite)); t.putInt("step", buildStep); }
            ListTag reps = new ListTag();
            reputation.forEach((u, v) -> { CompoundTag r = new CompoundTag(); r.putUUID("p", u); r.putInt("v", v); reps.add(r); });
            t.put("rep", reps);
            return t;
        }

        static Town load(CompoundTag t) {
            Town w = new Town();
            w.hall = NbtUtils.readBlockPos(t.getCompound("hall"));
            w.name = t.getString("name");
            if (t.hasUUID("owner")) w.owner = t.getUUID("owner");
            if (t.hasUUID("mayor")) w.mayor = t.getUUID("mayor");
            w.treasury = t.getInt("treasury");
            w.level = Math.max(1, t.getInt("level"));
            w.lastDay = t.getLong("lastDay");
            for (Tag h : t.getList("houses", Tag.TAG_COMPOUND)) w.houses.add(NbtUtils.readBlockPos((CompoundTag) h));
            if (t.contains("site")) { w.buildSite = NbtUtils.readBlockPos(t.getCompound("site")); w.buildStep = t.getInt("step"); }
            for (Tag r : t.getList("rep", Tag.TAG_COMPOUND)) {
                CompoundTag c = (CompoundTag) r;
                w.reputation.put(c.getUUID("p"), c.getInt("v"));
            }
            return w;
        }
    }

    public final List<Town> towns = new ArrayList<>();

    public static TownData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TownData::load, TownData::new, "smartvillagers_towns");
    }

    public static TownData load(CompoundTag tag) {
        TownData d = new TownData();
        for (Tag t : tag.getList("towns", Tag.TAG_COMPOUND)) d.towns.add(Town.load((CompoundTag) t));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag l = new ListTag();
        for (Town t : towns) l.add(t.save());
        tag.put("towns", l);
        return tag;
    }

    @Nullable
    public Town nearest(BlockPos pos, double maxDist) {
        Town best = null;
        double bd = maxDist * maxDist;
        for (Town t : towns) {
            double d = t.hall.distSqr(pos);
            if (d <= bd) { bd = d; best = t; }
        }
        return best;
    }

    @Nullable
    public Town at(BlockPos hall) {
        for (Town t : towns) if (t.hall.equals(hall)) return t;
        return null;
    }
}
