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

    private static double ix, iy, iz;
    private static final List<net.minecraft.world.entity.Mob> pets = new ArrayList<>();

    private static void look(int delay, float y, float x) { then(delay, () -> { yaw = y; pitch = x; }); }

    /** stand at a place measured from the dungeon's middle floor */
    private static void view(String name, double x, double y, double z, float yw, float pt) {
        server(5, p -> cmd(p, "tp @s " + (ix + x) + " " + (iy + y) + " " + (iz - 46 + z)));
        then(2, () -> { yaw = yw; pitch = pt; });
        shot(50, name);
    }

    private static void where(String label) {
        server(1, p -> {
            for (var m : pets) System.out.println("SHOT MOB " + label + " " + m.getType().toShortString() + " y=" + String.format("%.2f", m.getY())
                    + " x=" + String.format("%.1f", m.getX()) + " z=" + String.format("%.1f", m.getZ()) + " wet=" + m.isInWater()
                    + " hp=" + m.getHealth() + " alive=" + m.isAlive());
        });
    }

    private static net.minecraft.world.entity.Mob summon(ServerPlayer p, String id, double x, double y, double z) {
        var m = (net.minecraft.world.entity.Mob) Creatures.TYPES.get(id).get().spawn(p.serverLevel(),
                net.minecraft.core.BlockPos.containing(x, y, z), net.minecraft.world.entity.MobSpawnType.COMMAND);
        m.setPersistenceRequired();
        pets.add(m);
        return m;
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doDaylightCycle false");
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "time set noon");
            cmd(p, "weather clear");
            cmd(p, "gamemode spectator");
            cmd(p, "effect give @s night_vision 6000 0 true");
        });
        look(5, 0, 0);
        server(20, p -> {
            long t0 = System.currentTimeMillis();
            cmd(p, "execute in minecraft:overworld run jr dungeon redstone");
            System.out.println("SHOT BUILT ms=" + (System.currentTimeMillis() - t0));
        });
        server(100, p -> { ix = p.getX(); iy = p.getY(); iz = p.getZ(); System.out.println("SHOT IN " + ix + " " + iy + " " + iz); });
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        view("d1_entrance", 0, 3, 56, 180, 0);
        view("d2_chamber", 0, 14, 24, 180, 8);
        view("d3_gallery", -24, 16, 20, -135, 15);
        view("d4_throne", 0, 8, -36, 180, 5);
        view("d5_works", 34, 9, 0, -90, 15);
        view("d6_quarters", -34, 10, 0, 90, 10);
        view("d7_vault", 36, 6, 36, -45, 25);
        view("d8_above", 0, 110, 66, 180, 55);
        server(10, p -> cmd(p, "tp @s " + (ix + 3000) + " 100 " + iz));
        server(20, p -> cmd(p, "jr dungeon lapis"));
        server(100, p -> { ix = p.getX(); iy = p.getY(); iz = p.getZ(); });
        view("e1_entrance", 0, 3, 56, 180, 0);
        view("e2_chamber", 0, 14, 24, 180, 8);
        view("e3_works", 34, 9, 0, -90, 15);
        // one that the world generator made by itself
        server(10, p -> {
            var c = Dungeon.centre(p.serverLevel().getSeed(), -200, -200);
            ix = c.getX(); iy = c.getY(); iz = c.getZ() + 46;
            System.out.println("SHOT NATURAL " + c.toShortString());
            cmd(p, "tp @s " + c.getX() + " " + (c.getY() + 14) + " " + (c.getZ() + 24));
        });
        look(2, 180, 8);
        shot(400, "n1_natural");
        view("n2_throne", 0, 8, -36, 180, 5);
        server(1, p -> System.out.println("SHOT NATURAL block=" + p.serverLevel().getBlockState(
                new net.minecraft.core.BlockPos((int) ix, (int) iy + 40, (int) iz - 46 + 64))));

        // wings and fins
        server(10, p -> {
            cmd(p, "tp @s 0.5 201 0");
        });
        server(100, p -> {
            cmd(p, "fill -30 198 -20 30 198 45 grass_block");
            cmd(p, "fill -12 199 14 12 209 34 glass hollow");
            cmd(p, "fill -11 200 15 11 208 33 water");
            cmd(p, "fill -11 209 15 11 209 33 air");
        });
        server(20, p -> {
            summon(p, "harpy", -6, 199, 8);
            summon(p, "ender_moth", 0, 199, 8);
            summon(p, "cinder_imp", 6, 199, 8);
            summon(p, "star_jelly", 3, 199, 6);
            summon(p, "reef_shark", -5, 202, 20);
            summon(p, "merrow", 0, 202, 22);
            summon(p, "tide_serpent", 5, 203, 26);
            summon(p, "zap_jelly", 3, 204, 18);
        });
        where("start");
        server(5, p -> cmd(p, "tp @s 0.5 203 -4"));
        look(2, 0, 5);
        shot(60, "f1_idle"); where("3s");
        shot(60, "f2_idle"); where("6s");
        shot(60, "f3_idle"); where("9s");
        server(5, p -> { cmd(p, "gamemode survival"); cmd(p, "effect give @s resistance 600 4 true"); cmd(p, "tp @s 0.5 199 2");
            for (var m : pets) if (!m.isInWater()) m.setTarget(p); });
        look(2, 0, -15);
        shot(25, "f4_chase"); where("chase1");
        shot(25, "f5_chase"); where("chase2");
        shot(25, "f6_chase"); where("chase3");
        server(1, p -> { System.out.println("SHOT PLAYER hp=" + p.getHealth()); });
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
