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

    private static Creatures.Creature gob;
    private static final String[] BATCH = {"thornling", "sand_skitter", "leech_queen", "crystal_crab", "snapjaw", "lava_crawler", "rift_crawler", "spark_mite", "diamond_crawler", "will_o_wisp", "gilded_wraith", "prism_wisp", "star_jelly", "zap_jelly", "ink_horror", "puffer_fiend", "reef_shark", "piranha", "gulper_angler", "electric_eel", "tide_serpent", "goblin_shaman", "goblin_thief", "goblin_brute", "goblin_sapper", "mossling", "briar_witch", "tomb_ratkin", "bandit_fox", "deep_gremlin", "cinder_kobold", "rock_ogre", "stone_shambler", "ash_brute", "powder_brute", "lapis_golem", "redstone_construct", "obsidian_golem", "soul_reaver", "wart_shaman", "void_stalker", "nugget_gnome", "lapis_shaman", "void_acolyte", "merrow"};

    private static Creatures.Creature put(ServerLevel level, String id, double x, double z, float turn) {
        var m = Creatures.TYPES.get(id).get().create(level);
        m.moveTo(x, 199, z, 180 + turn, 0);
        m.setYHeadRot(180 + turn);
        m.yBodyRot = 180 + turn;
        m.setNoAi(true);
        m.setPersistenceRequired();
        level.addFreshEntity(m);
        return m;
    }

    private static void clear(ServerLevel level, ServerPlayer p) {
        level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60)).forEach(Mob::discard);
    }

    /** two of each, turned different ways, close to the camera */
    private static void pair(String id, String name, float a, float b, boolean windup) {
        server(5, p -> {
            clear(p.serverLevel(), p);
            put(p.serverLevel(), id, 1.9, -.6, a);
            put(p.serverLevel(), id, -.9, -.6, b).winding(windup);
        });
        shot(35, name);
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "gamerule doDaylightCycle false");
            cmd(p, "weather clear 100000");
            cmd(p, "time set 6000");
            cmd(p, "tp @s 0.5 199 -4.6");
        });
        server(200, p -> cmd(p, "fill -12 198 -8 12 198 8 smooth_stone"));
        then(5, () -> { Minecraft.getInstance().options.hideGui = true; yaw = 0; pitch = 18; });
        for (String id : BATCH) {
            pair(id, "a_" + id, 20, -35, false);
            pair(id, "b_" + id, 145, 15, true);
        }
        for (int from = 0, row = 0; from < BATCH.length; from += 7, row++) {
            final int start = from, n = Math.min(7, BATCH.length - from);
            server(5, p -> {
                clear(p.serverLevel(), p);
                for (int i = 0; i < n; i++) put(p.serverLevel(), BATCH[start + i], 6.6 - i * 2.2, 3.2, 25);
            });
            shot(40, "c_family" + row);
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
