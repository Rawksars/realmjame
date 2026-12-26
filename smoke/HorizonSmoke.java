package com.james.horizon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = LastHorizon.ID, value = Dist.CLIENT)
public class HorizonSmoke {
    private static boolean started;
    private static int t, wait;
    private static float yaw = 0, pitch = -35;

    private static void cmd(String c) { Minecraft.getInstance().player.connection.sendCommand(c); }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
        var s = LastHorizon.latest;
        System.out.println("SHOT " + name + " dim=" + mc.level.dimension().location() + (s == null ? " no sync"
                : " active=" + s.active() + " armed=" + s.armed() + " progress=" + s.progress()));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            }
            return;
        }
        if (mc.player == null || mc.level == null) return;
        t++;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.getAbilities().flying = true;
        if (t == 20) { cmd("gamerule doMobSpawning false"); cmd("time set 6000"); cmd("gamerule doDaylightCycle false"); cmd("tp @s 0 140 0"); mc.options.hideGui = true; mc.options.fov().set(100); cmd("horizon direction 0"); }
        if (t == 60) cmd("horizon aftermath");
        if (t == 140) shot("a_day");
        if (t == 150) { pitch = -75; }
        if (t == 180) shot("b_overhead");
        if (t == 190) { cmd("time set 18000"); pitch = -35; }
        if (t == 260) shot("c_night");
        if (t == 265) { yaw = 180; }
        if (t == 300) shot("d_night_behind");
        // an incursion under way must not reach the Nether or the End
        if (t == 310) { cmd("time set 6000"); cmd("horizon start"); cmd("horizon goto 80"); mc.options.hideGui = false; yaw = 0; pitch = 0; }
        if (t == 700) shot("e_overworld_incursion");
        if (t == 710) cmd("execute in minecraft:the_nether run tp @s 0 90 0");
        if (t == 950) shot("f_nether");
        if (t == 960) { cmd("execute in minecraft:the_end run tp @s 0 90 0"); pitch = -20; }
        if (t == 1200) shot("g_end");
        if (t == 1210) { cmd("execute in minecraft:overworld run tp @s 0 140 0"); }
        if (t == 1250) cmd("horizon stop");
        if (t == 1350) { shot("h_stopped"); mc.stop(); }
    }
}
