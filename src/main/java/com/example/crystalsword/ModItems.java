package com.example.crystalsword;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, CrystalSwordMod.MODID);

    // SwordItem(tier, attackDamageModifier, attackSpeedModifier, properties)
    // скорость атаки: 4.0 + (-2.4) = 1.6, как у обычных мечей
    public static final RegistryObject<Item> CRYSTAL_BLADE = ITEMS.register("crystal_blade",
            () -> new SwordItem(ModTiers.CRYSTAL, 3, -2.4F, new Item.Properties().rarity(Rarity.RARE)));
}
