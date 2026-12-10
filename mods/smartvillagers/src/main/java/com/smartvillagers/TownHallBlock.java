package com.smartvillagers;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;

public class TownHallBlock extends Block {
    private static final String[] TOWN_NAMES = {"Берёзовка", "Дубрава", "Каменка", "Ольховка", "Сосновый Бор",
            "Медовка", "Ручьёво", "Златоград", "Луговое", "Вишнёвка", "Озёрск", "Ясная Поляна"};

    public TownHallBlock(Properties p) { super(p); }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!(level instanceof ServerLevel sl)) return;
        TownData data = TownData.get(sl);
        if (data.nearest(pos, 96) != null) {
            if (placer instanceof Player p)
                p.sendSystemMessage(Component.literal("Рядом уже есть мэрия! Эта мэрия неактивна.").withStyle(ChatFormatting.RED));
            return;
        }
        TownData.Town t = new TownData.Town();
        t.hall = pos.immutable();
        t.name = TOWN_NAMES[sl.random.nextInt(TOWN_NAMES.length)];
        if (placer != null) t.owner = placer.getUUID();
        data.towns.add(t);
        data.setDirty();
        if (placer instanceof Player p)
            p.sendSystemMessage(Component.literal("Основан город «" + t.name + "»! Жители в радиусе 48 блоков станут горожанами.")
                    .withStyle(ChatFormatting.GOLD));
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            TownData data = TownData.get(sl);
            TownData.Town t = data.at(pos);
            if (t != null) { data.towns.remove(t); data.setDirty(); }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide || hand != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
        TownData data = TownData.get((ServerLevel) level);
        TownData.Town t = data.at(pos);
        if (t == null) {
            player.sendSystemMessage(Component.literal("Эта мэрия неактивна."));
            return InteractionResult.CONSUME;
        }
        // Шифт + ПКМ владельцем — забрать казну
        if (player.isShiftKeyDown() && player.getUUID().equals(t.owner)) {
            int take = Math.min(64, t.treasury);
            if (take > 0) {
                t.treasury -= take;
                data.setDirty();
                ItemStack em = new ItemStack(Items.EMERALD, take);
                if (!player.getInventory().add(em)) player.drop(em, false);
            }
            player.sendSystemMessage(Component.literal("Вы забрали из казны " + take + " изумрудов.").withStyle(ChatFormatting.GREEN));
            return InteractionResult.CONSUME;
        }
        // Пожертвовать изумруды
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.EMERALD)) {
            int n = held.getCount();
            t.treasury += n;
            t.addRep(player.getUUID(), Math.max(1, n / 4));
            held.shrink(n);
            data.setDirty();
            player.sendSystemMessage(Component.literal("Вы пожертвовали " + n + " изумрудов. Жители благодарны!").withStyle(ChatFormatting.GREEN));
            return InteractionResult.CONSUME;
        }
        String mayor = VillageEvents.mayorName((ServerLevel) level, t);
        player.sendSystemMessage(Component.literal("=== Мэрия города «" + t.name + "» ===").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("Уровень: " + t.level + "  |  Мэр: " + mayor));
        player.sendSystemMessage(Component.literal("Население: " + t.population + " / " + t.beds() + " мест  |  Домов: " + t.houses.size()));
        player.sendSystemMessage(Component.literal("Казна: " + t.treasury + " изумр.  |  Налог: " + t.taxRate() + " с жителя в день"));
        player.sendSystemMessage(Component.literal("Стройка: " + (t.buildSite != null ? "идёт (" + t.buildStep + "/" + HouseTemplate.size() + ")" : "нет")));
        int rep = t.rep(player.getUUID());
        ChatFormatting c = rep >= 20 ? ChatFormatting.GREEN : rep <= -30 ? ChatFormatting.RED : ChatFormatting.YELLOW;
        player.sendSystemMessage(Component.literal("Ваша репутация: " + rep + " (" + VillageEvents.repTitle(rep) + ")").withStyle(c));
        return InteractionResult.CONSUME;
    }
}
