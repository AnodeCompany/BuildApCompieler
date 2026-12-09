package com.example.crystalsword;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

@Mod(CrystalSwordMod.MODID)
public class CrystalSwordMod {
    public static final String MODID = "crystalsword";

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("crystalsword_tab",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.crystalsword_tab"))
                    .icon(() -> new ItemStack(ModItems.CRYSTAL_BLADE.get()))
                    .displayItems((params, output) -> output.accept(ModItems.CRYSTAL_BLADE.get()))
                    .build());

    public CrystalSwordMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(bus);
        TABS.register(bus);
    }
}
