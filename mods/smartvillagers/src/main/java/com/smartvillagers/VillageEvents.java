package com.smartvillagers;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.List;
import java.util.UUID;

public class VillageEvents {
    public static final int RADIUS = 48;
    private static final int HOUSE_COST = 20;
    private static final int BABY_COST = 5;

    // ---------- Имена ----------
    @SubscribeEvent
    public void onJoin(EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntity() instanceof Villager v)) return;
        CompoundTag d = v.getPersistentData();
        if (!d.contains("sv_name")) d.putString("sv_name", Names.randomName(v.getRandom()));
        refreshLabel(v, false);
    }

    public static void refreshLabel(Villager v, boolean mayor) {
        String name = v.getPersistentData().getString("sv_name");
        String label = name + " [" + (mayor ? "★ Мэр" : Names.profession(v)) + "]";
        v.setCustomName(Component.literal(label).withStyle(mayor ? ChatFormatting.GOLD : ChatFormatting.WHITE));
        v.setCustomNameVisible(true);
    }

    // ---------- Репутация ----------
    public static String repTitle(int rep) {
        if (rep >= 60) return "Герой города";
        if (rep >= 20) return "Друг";
        if (rep > -30) return "Чужак";
        if (rep > -70) return "Нежеланный гость";
        return "Враг народа";
    }

    private static TownData.Town townOf(Villager v) {
        if (!(v.level() instanceof ServerLevel sl)) return null;
        return TownData.get(sl).nearest(v.blockPosition(), RADIUS);
    }

    @SubscribeEvent
    public void onTrade(TradeWithVillagerEvent e) {
        if (!(e.getAbstractVillager() instanceof Villager v)) return;
        TownData.Town t = townOf(v);
        if (t == null) return;
        t.addRep(e.getEntity().getUUID(), 1);
        t.treasury += 1; // торговая пошлина
        TownData.get((ServerLevel) v.level()).setDirty();
    }

    @SubscribeEvent
    public void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide || !(e.getTarget() instanceof Villager v) || v.isBaby()) return;
        TownData.Town t = townOf(v);
        if (t == null) return;
        int rep = t.rep(e.getEntity().getUUID());
        if (rep <= -30) {
            e.getEntity().sendSystemMessage(Component.literal(v.getPersistentData().getString("sv_name")
                    + ": «Я с тобой торговать не буду!»").withStyle(ChatFormatting.RED));
            e.setCanceled(true);
            return;
        }
        // скидка/наценка: +-1 изумруд за каждые 20 репутации
        int diff = -rep / 20;
        if (diff != 0) for (MerchantOffer o : v.getOffers()) o.addToSpecialPriceDiff(diff);
    }

    @SubscribeEvent
    public void onHurt(LivingHurtEvent e) {
        if (!(e.getEntity() instanceof Villager v) || !(e.getSource().getEntity() instanceof Player p)) return;
        TownData.Town t = townOf(v);
        if (t == null) return;
        t.addRep(p.getUUID(), -5);
        TownData.get((ServerLevel) v.level()).setDirty();
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof Villager v) || !(v.level() instanceof ServerLevel sl)) return;
        TownData.Town t = townOf(v);
        if (t == null) return;
        if (e.getSource().getEntity() instanceof Player p) {
            t.addRep(p.getUUID(), -40);
            p.sendSystemMessage(Component.literal("Город «" + t.name + "» скорбит. Ваша репутация сильно упала.").withStyle(ChatFormatting.DARK_RED));
        }
        if (v.getUUID().equals(t.mayor)) t.mayor = null;
        TownData.get(sl).setDirty();
    }

    // ---------- Жизнь города ----------
    @SubscribeEvent
    public void onTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        long time = level.getGameTime();
        if (time % 10 != 0) return;
        TownData data = TownData.get(level);
        for (TownData.Town t : data.towns) {
            if (!level.isLoaded(t.hall)) continue;
            if (t.buildSite != null) buildStep(level, t);
            if (time % 200 == 0) updateCitizens(level, t);
            long day = level.getDayTime() / 24000L;
            if (day != t.lastDay) {
                if (t.lastDay >= 0) newDay(level, t);
                t.lastDay = day;
            }
            data.setDirty();
        }
    }

    private static List<Villager> citizens(ServerLevel level, TownData.Town t) {
        return level.getEntitiesOfClass(Villager.class, new AABB(t.hall).inflate(RADIUS));
    }

    private static void updateCitizens(ServerLevel level, TownData.Town t) {
        List<Villager> list = citizens(level, t);
        t.population = list.size();
        // выборы мэра: самый опытный взрослый житель
        Entity cur = t.mayor == null ? null : level.getEntity(t.mayor);
        if (!(cur instanceof Villager) || !cur.isAlive() || cur.distanceToSqr(t.hall.getCenter()) > RADIUS * RADIUS) {
            Villager best = null;
            for (Villager v : list)
                if (!v.isBaby() && (best == null || v.getVillagerXp() > best.getVillagerXp())) best = v;
            UUID old = t.mayor;
            t.mayor = best == null ? null : best.getUUID();
            if (best != null && !best.getUUID().equals(old))
                broadcast(level, t, "В городе «" + t.name + "» избран новый мэр: " + best.getPersistentData().getString("sv_name") + "!");
        }
        for (Villager v : list) refreshLabel(v, v.getUUID().equals(t.mayor));
        // мэр не уходит далеко от мэрии
        if (t.mayor != null && level.getEntity(t.mayor) instanceof Villager m && m.distanceToSqr(t.hall.getCenter()) > 100)
            m.getNavigation().moveTo(t.hall.getX() + 0.5, t.hall.getY() + 1, t.hall.getZ() + 2.5, 0.6);
    }

    private static void newDay(ServerLevel level, TownData.Town t) {
        List<Villager> list = citizens(level, t);
        t.population = list.size();
        // налоги
        int workers = 0;
        for (Villager v : list) {
            if (v.isBaby()) continue;
            String p = v.getVillagerData().getProfession().name();
            if (!p.equals("none") && !p.equals("nitwit")) workers++;
        }
        int tax = workers * t.taxRate();
        t.treasury += tax;
        // развитие
        int newLevel = Math.min(5, 1 + t.houses.size() / 2 + (t.population >= 10 ? 1 : 0));
        if (newLevel > t.level) broadcast(level, t, "Город «" + t.name + "» вырос до уровня " + newLevel + "!");
        t.level = Math.max(t.level, newLevel);
        // размножение: если есть свободные кровати и деньги
        if (t.population >= 2 && t.population < t.beds() && t.treasury >= BABY_COST) {
            Villager baby = EntityType.VILLAGER.create(level);
            if (baby != null) {
                BlockPos sp = t.hall.above().south(2);
                baby.moveTo(sp.getX() + 0.5, sp.getY(), sp.getZ() + 0.5, 0, 0);
                baby.finalizeSpawn(level, level.getCurrentDifficultyAt(sp), MobSpawnType.BREEDING, null, null);
                baby.setAge(-24000);
                level.addFreshEntity(baby);
                t.treasury -= BABY_COST;
                broadcast(level, t, "В городе «" + t.name + "» родился ребёнок: " + baby.getPersistentData().getString("sv_name") + "!");
            }
        }
        // новая стройка
        if (t.buildSite == null && t.treasury >= HOUSE_COST && t.houses.size() < t.level * 3 && t.population >= t.beds() - 1) {
            BlockPos site = pickSite(level, t);
            if (site != null) {
                t.treasury -= HOUSE_COST;
                t.buildSite = site;
                t.buildStep = 0;
                broadcast(level, t, "Жители города «" + t.name + "» начали строить новый дом!");
            }
        }
        broadcast(level, t, "Новый день в «" + t.name + "»: собрано налогов " + tax + ", казна " + t.treasury + ".");
    }

    private static BlockPos pickSite(ServerLevel level, TownData.Town t) {
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
        int n = t.houses.size();
        int ring = 1 + n / dirs.length;
        for (int i = 0; i < dirs.length; i++) {
            int[] d = dirs[(n + i) % dirs.length];
            int x = t.hall.getX() + d[0] * 11 * ring - 3;
            int z = t.hall.getZ() + d[1] * 11 * ring - 3;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + 3, z + 3) - 1;
            BlockPos p = new BlockPos(x, y, z);
            boolean taken = false;
            for (BlockPos h : t.houses) if (h.distSqr(p) < 64) taken = true;
            if (!taken && level.getFluidState(p).isEmpty() && Math.abs(y - t.hall.getY()) < 8) return p;
        }
        return null;
    }

    private static void buildStep(ServerLevel level, TownData.Town t) {
        BlockPos site = t.buildSite;
        // строитель: ближайший каменщик или любой взрослый житель
        Villager builder = null;
        for (Villager v : citizens(level, t)) {
            if (v.isBaby()) continue;
            if (builder == null || v.getVillagerData().getProfession().name().equals("mason")) builder = v;
            if (v.getVillagerData().getProfession().name().equals("mason")) break;
        }
        if (builder != null && builder.distanceToSqr(site.getCenter()) > 36)
            builder.getNavigation().moveTo(site.getX() + 3.5, site.getY() + 1, site.getZ() - 1.5, 0.6);
        for (int k = 0; k < 2 && t.buildStep < HouseTemplate.size(); k++, t.buildStep++) {
            HouseTemplate.Entry en = HouseTemplate.get(t.buildStep);
            BlockPos p = site.offset(en.rel());
            if (!en.state().isAir() || !level.getBlockState(p).isAir()) level.setBlock(p, en.state(), 3);
        }
        if (builder != null) builder.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (t.buildStep >= HouseTemplate.size()) {
            t.houses.add(site);
            t.buildSite = null;
            t.buildStep = 0;
            broadcast(level, t, "В городе «" + t.name + "» построен дом №" + t.houses.size() + "!");
        }
    }

    public static String mayorName(ServerLevel level, TownData.Town t) {
        if (t.mayor != null && level.getEntity(t.mayor) instanceof Villager m) return m.getPersistentData().getString("sv_name");
        return "не избран";
    }

    private static void broadcast(ServerLevel level, TownData.Town t, String msg) {
        for (ServerPlayer p : level.players())
            if (p.distanceToSqr(t.hall.getCenter()) < 128 * 128)
                p.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.AQUA));
    }
}
