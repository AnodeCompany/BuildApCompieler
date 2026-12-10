package com.handfix;

import com.mojang.blaze3d.platform.Window;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Ванильный рендер рук рассчитан на 16:9. На 4:3 / 5:4 горизонтальный обзор уже,
 * и правая рука уезжает за край экрана. Мод сдвигает руки к центру.
 */
@Mod("handfix")
public class HandFix {
    static final ForgeConfigSpec SPEC;
    static final ForgeConfigSpec.BooleanValue AUTO;
    static final ForgeConfigSpec.DoubleValue STRENGTH, EXTRA_X, EXTRA_Y, EXTRA_Z;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        AUTO = b.comment("Автоматически сдвигать руки по соотношению сторон окна").define("auto", true);
        STRENGTH = b.comment("Сила автосдвига").defineInRange("strength", 0.35, 0.0, 2.0);
        EXTRA_X = b.comment("Доп. сдвиг к центру (+) / к краю (-)").defineInRange("extraX", 0.0, -1.0, 1.0);
        EXTRA_Y = b.comment("Доп. сдвиг вверх (+) / вниз (-)").defineInRange("extraY", 0.0, -1.0, 1.0);
        EXTRA_Z = b.comment("Доп. сдвиг дальше (-) / ближе (+)").defineInRange("extraZ", 0.0, -1.0, 1.0);
        SPEC = b.build();
    }

    /** Сколько уже сдвинуто в текущем кадре (pose stack общий для обеих рук). */
    private static double appliedX, appliedY, appliedZ;

    public HandFix() {
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY, (a, b) -> true));
        if (FMLEnvironment.dist != Dist.CLIENT) return;
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, SPEC);
        MinecraftForge.EVENT_BUS.addListener(HandFix::onRenderTick);
        MinecraftForge.EVENT_BUS.addListener(HandFix::onRenderHand);
        MinecraftForge.EVENT_BUS.addListener(HandFix::onCommands);
    }

    private static void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) { appliedX = 0; appliedY = 0; appliedZ = 0; }
    }

    private static double inward() {
        double x = EXTRA_X.get();
        if (AUTO.get()) {
            Window w = Minecraft.getInstance().getWindow();
            double aspect = (double) w.getWidth() / Math.max(1, w.getHeight());
            x += Math.max(0, 16.0 / 9.0 - aspect) * STRENGTH.get();
        }
        return x;
    }

    private static void onRenderHand(RenderHandEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        HumanoidArm main = mc.player.getMainArm();
        HumanoidArm arm = e.getHand() == InteractionHand.MAIN_HAND ? main : main.getOpposite();
        double side = arm == HumanoidArm.RIGHT ? -1 : 1; // правая рука едет влево, левая вправо
        double tx = inward() * side, ty = EXTRA_Y.get(), tz = EXTRA_Z.get();
        // убираем сдвиг, оставшийся от предыдущей руки в этом кадре
        e.getPoseStack().translate(tx - appliedX, ty - appliedY, tz - appliedZ);
        appliedX = tx; appliedY = ty; appliedZ = tz;
    }

    private static void onCommands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("handfix")
                .executes(c -> { show(); return 1; })
                .then(Commands.literal("auto").executes(c -> { AUTO.set(!AUTO.get()); SPEC.save(); show(); return 1; }))
                .then(Commands.literal("reset").executes(c -> {
                    EXTRA_X.set(0.0); EXTRA_Y.set(0.0); EXTRA_Z.set(0.0); STRENGTH.set(0.35); AUTO.set(true);
                    SPEC.save(); show(); return 1; }))
                .then(Commands.literal("strength").then(Commands.argument("v", DoubleArgumentType.doubleArg(0, 2))
                        .executes(c -> { STRENGTH.set(DoubleArgumentType.getDouble(c, "v")); SPEC.save(); show(); return 1; })))
                .then(Commands.literal("x").then(Commands.argument("v", DoubleArgumentType.doubleArg(-1, 1))
                        .executes(c -> { EXTRA_X.set(DoubleArgumentType.getDouble(c, "v")); SPEC.save(); show(); return 1; })))
                .then(Commands.literal("y").then(Commands.argument("v", DoubleArgumentType.doubleArg(-1, 1))
                        .executes(c -> { EXTRA_Y.set(DoubleArgumentType.getDouble(c, "v")); SPEC.save(); show(); return 1; })))
                .then(Commands.literal("z").then(Commands.argument("v", DoubleArgumentType.doubleArg(-1, 1))
                        .executes(c -> { EXTRA_Z.set(DoubleArgumentType.getDouble(c, "v")); SPEC.save(); show(); return 1; }))));
    }

    private static void show() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.sendSystemMessage(Component.literal(String.format(
                "HandFix: auto=%s strength=%.2f x=%.2f y=%.2f z=%.2f (итоговый сдвиг %.2f)",
                AUTO.get(), STRENGTH.get(), EXTRA_X.get(), EXTRA_Y.get(), EXTRA_Z.get(), inward())));
    }
}
