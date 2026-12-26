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
public class InvSmoke {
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

    /** a lit stone room high in the air, with a row of creatures facing the camera */
    private static void lineup(int delay, String name, int from, int count) {
        server(delay, p -> {
            ServerLevel level = p.serverLevel();
            level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60)).forEach(Mob::discard);
            var ids = new ArrayList<>(Creatures.DEFS.keySet());
            for (int i = from; i < Math.min(ids.size(), from + count); i++) {
                int n = i - from;
                var type = Creatures.TYPES.get(ids.get(i)).get();
                Mob m = type.create(level);
                double x = (n % 6 - 2.5) * 2.4, z = 5 + (n / 6) * 3.0, y = 200 + (n / 6) * 1.2;
                m.moveTo(x + .5, y, z, 180, 0);
                m.setYHeadRot(180);
                m.yBodyRot = 180;
                m.setNoAi(true);
                m.setNoGravity(true);
                level.addFreshEntity(m);
            }
            System.out.println("SHOT spawned " + name + " " + ids.size());
        });
        then(5, () -> { yaw = 0; pitch = 10; });
        shot(30, name);
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "effect give @s night_vision infinite 0 true");
        });
        String[] kinds = {"redstone", "gunpowder", "goblin", "diamond"};
        int[] layouts = {3, 2, 3, 2};
        for (int i = 0; i < kinds.length; i++) {
            int n = i, layout = layouts[i];
            int cx = 200 + i * 100;
            server(10, p -> { p.setGameMode(GameType.SPECTATOR); p.teleportTo(cx + .5, 80, .5); });
            server(60, p -> {
                ServerLevel level = p.serverLevel();
                MineGen.build(level, p.getRandom(), new BlockPos(cx, -20, 0), kinds[n], layout);
                // stand in the biggest pocket of air near the middle
                BlockPos best = null;
                int most = -1;
                for (BlockPos q : BlockPos.betweenClosed(cx - 14, -22, -14, cx + 14, -8, 14)) {
                    if (!level.isEmptyBlock(q) || !level.isEmptyBlock(q.above())) continue;
                    int open = 0;
                    for (int d = -12; d <= 12; d++) if (level.isEmptyBlock(q.offset(d, 0, 0))) open++;
                    if (open > most) { most = open; best = q.immutable(); }
                }
                int air = 0;
                for (BlockPos q : BlockPos.betweenClosed(cx - 23, -35, -23, cx + 23, -1, 23)) if (level.isEmptyBlock(q)) air++;
                System.out.println("SHOT " + kinds[n] + " layout " + layout + " air=" + air + " stand=" + best);
                p.teleportTo(best.getX() + .5, best.getY(), best.getZ() + .5);
            });
            then(5, () -> { Minecraft.getInstance().options.hideGui = true; Minecraft.getInstance().options.fov().set(100); yaw = -90; pitch = 10; });
            shot(120, "g_" + kinds[i] + "_" + MineGen.LAYOUTS[layout] + "_a");
            then(1, () -> yaw = 90);
            shot(20, "g_" + kinds[i] + "_" + MineGen.LAYOUTS[layout] + "_b");
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                build();
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
