package com.james.horizon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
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
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = LastHorizon.ID, value = Dist.CLIENT)
public class ClientSmoke {
    private static boolean started;
    private static int t, wait;
    private static float pitch = -55, yaw = 0;

    private static void cmd(String c) { Minecraft.getInstance().player.connection.sendCommand(c); }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
        System.out.println("SHOT " + name + " t=" + t + " fps=" + mc.getFps() + " y=" + mc.player.getY());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            }
            return;
        }
        if (mc.player == null) return;
        if (mc.screen != null) mc.setScreen(null);
        t++;
        mc.player.setXRot(pitch);
        mc.player.setYRot(yaw);
        if (t == 20) {
            cmd("gamerule doDaylightCycle false");
            cmd("gamerule doWeatherCycle false");
            cmd("gamerule doMobSpawning false");
            cmd("time set 6000");
            cmd("horizon start 1000");
            cmd("horizon pause");
        }
        if (t == 60) cmd("horizon goto 30");
        if (t == 500) shot("a30_up");
        if (t == 510) cmd("horizon goto 55");
        if (t == 800) shot("b55_up");
        if (t == 802) pitch = -20;
        if (t == 830) shot("b55_low");
        if (t == 840) { pitch = -55; cmd("horizon goto 72"); }
        if (t == 1100) shot("c72_up");
        if (t == 1102) pitch = -20;
        if (t == 1130) shot("c72_low");
        if (t == 1140) { pitch = -55; cmd("horizon goto 88"); }
        if (t == 1420) shot("d88_up");
        if (t == 1422) pitch = -15;
        if (t == 1450) shot("d88_low");
        if (t == 1460) { pitch = -8; cmd("horizon travel"); }
        if (t == 1800) shot("e_other_a");
        if (t == 1802) yaw = 180;
        if (t == 1830) shot("e_other_b");
        if (t == 1832) pitch = -45;
        if (t == 1860) shot("e_other_up");
        if (t == 1870) { pitch = -30; yaw = 0; cmd("horizon home"); }
        if (t == 2000) { cmd("horizon goto 99.6"); cmd("horizon speed 4"); cmd("horizon resume"); }
        if (t > 2000 && t <= 2600 && t % 40 == 0) shot("f_collide_" + t);
        if (t == 2620) {
            cmd("horizon pause");
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                BlockPos at = p.blockPosition();
                PacketDistributor.sendToPlayer(p, new LastHorizon.Fx(6, at, at, 420));
            });
        }
        if (t > 2620 && t <= 3040 && t % 40 == 0) shot("g_destroy_" + t);
        if (t == 3060) mc.stop();
    }
}
