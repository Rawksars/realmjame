package com.james.realm;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = JamesRealm.ID, value = Dist.CLIENT)
public class JrSmoke {
    private static boolean started;
    private static int wait, index, t;
    private static float yaw, pitch;
    private static volatile boolean ready = true;
    private record Step(int delay, Runnable run) {}
    private static final List<Step> steps = new ArrayList<>();

    private static void then(int delay, Runnable r) { steps.add(new Step(delay, r)); }

    private static void server(int delay, Consumer<ServerPlayer> work) {
        then(delay, () -> {
            ready = false;
            var s = Minecraft.getInstance().getSingleplayerServer();
            s.execute(() -> {
                try { work.accept(s.getPlayerList().getPlayers().get(0)); }
                catch (Throwable x) { System.out.println("SHOT FAIL " + x); x.printStackTrace(); }
                ready = true;
            });
        });
    }

    private static void cmd(ServerPlayer p, String c) {
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c);
    }

    private static void shot(int delay, String name) {
        then(delay, () -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
            System.out.println("SHOT " + name);
        });
    }

    private static final List<Companion> friends = new ArrayList<>();
    private static TorrentTorment boss;

    private static void say(ServerPlayer p, String text) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ServerChatEvent(p, text, net.minecraft.network.chat.Component.literal(text)));
    }

    private static void report(String when) {
        for (Companion c : friends) {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < c.pack.getContainerSize(); i++) if (!c.pack.getItem(i).isEmpty()) s.append(c.pack.getItem(i)).append(", ");
            System.out.println("SHOT STATE " + when + " " + c.who() + " " + c.order() + " alive=" + c.isAlive() + " hp=" + c.getHealth() + " at=" + c.blockPosition() + " pack=" + s);
        }
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "gamerule doDaylightCycle false");
            cmd(p, "weather clear 100000");
            cmd(p, "time set 6000");
            cmd(p, "tp @s 0.5 199 -6");
        });
        server(200, p -> {
            cmd(p, "fill -30 198 -20 30 198 45 grass_block");
            cmd(p, "fill 12 199 6 12 204 6 oak_log");
        });
        server(20, p -> {
            for (int i = 0; i < 5; i++) {
                Companion c = Companions.spawn(p.serverLevel(), new net.minecraft.core.BlockPos(4 - i * 2, 199, 1));
                c.setYRot(180); c.yBodyRot = 180; c.setYHeadRot(180);
                c.setNoAi(true);
                friends.add(c);
            }
        });
        then(10, () -> { yaw = 0; pitch = 12; });
        shot(40, "r1_strangers");
        server(5, p -> {
            for (Companion c : friends) {
                c.setNoAi(false);
                var t = new net.minecraft.nbt.CompoundTag();
                c.addAdditionalSaveData(t);
                t.putUUID("Owner", p.getUUID());
                c.readAdditionalSaveData(t);
            }
            var a = friends.get(0);
            a.pack.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
            a.pack.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
            a.pack.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            a.pack.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
            friends.get(1).pack.addItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            say(p, "guys follow me");
            say(p, friends.get(1).who() + " go chop some wood");
        });
        shot(60, "r2_chat");
        server(5, p -> friends.get(0).sendMenu(p));
        shot(30, "r3_menu");
        then(5, () -> Minecraft.getInstance().setScreen(null));
        server(200, p -> report("after-chop"));
        shot(5, "r4_after");
        server(5, p -> {
            say(p, "everyone follow me");
            cmd(p, "gamemode survival");
            cmd(p, "effect give @s resistance 600 3 true");
            cmd(p, "effect give @s regeneration 600 4 true");
            cmd(p, "tp @s 0.5 199 -10");
            boss = TorrentTorment.summon(p.serverLevel(), new net.minecraft.core.BlockPos(0, 199, 18));
            boss.setNoAi(true);
        });
        server(5, p -> {
            friends.get(0).command(p, Companion.Order.TANK);
            friends.get(1).command(p, Companion.Order.HEAL);
        });
        then(5, () -> { yaw = 0; pitch = -14; });
        shot(90, "t1_arrive");
        shot(17, "t2_arrive");
        server(5, p -> cmd(p, "tp @s 0.5 199 0"));
        then(5, () -> { yaw = 0; pitch = -24; });
        shot(60, "t2_close");
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(20, "t2_close_clean");
        server(2, p -> cmd(p, "tp @s 0.5 199 -10"));
        then(2, () -> { Minecraft.getInstance().options.hideGui = false; pitch = -16; });
        server(5, p -> boss.setNoAi(false));
        for (int i = 0; i < 6; i++) {
            server(1, p -> { boss.hurt(p.damageSources().playerAttack(p), 30); });
            shot(45, "t3_fight" + i);
        }
        server(1, p -> { report("mid-fight"); System.out.println("SHOT BOSS hp=" + boss.getHealth() + " at=" + boss.blockPosition()); boss.setHealth(boss.getMaxHealth() * .12f); });
        for (int i = 0; i < 4; i++) shot(50, "t4_low" + i);
        server(1, p -> { report("low"); System.out.println("SHOT PLAYER hp=" + p.getHealth()); boss.hurt(p.damageSources().genericKill(), 100000); });
        shot(40, "t5_dead");
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                build();
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            }
            return;
        }
        if (mc.player == null || mc.level == null || !ready) return;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yBodyRot = yaw;
        mc.player.yHeadRot = yaw;
        if (mc.player.getAbilities().mayfly) mc.player.getAbilities().flying = true;
        if (index >= steps.size()) { mc.stop(); return; }
        if (++t >= steps.get(index).delay()) { t = 0; steps.get(index++).run().run(); }
    }
}
