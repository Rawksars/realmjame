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

    private static void golems(String when) {
        server(1, p -> { for (var g : p.serverLevel().getEntitiesOfClass(Golem.class, p.getBoundingBox().inflate(20)))
            System.out.println("SHOT GOLEM " + when + " " + String.format("%.3f %.3f %.3f", g.getX(), g.getY(), g.getZ()) + " push=" + g.isPushable()); });
    }

    private static void event(String id, int run, String shotName) {
        server(5, p -> cmd(p, "worldevent start " + id));
        server(run, p -> {
            var tagged = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48), x -> x.getPersistentData().contains("jr_event"));
            System.out.println("SHOT EVENT " + id + " on=" + Events.is(id) + " brought=" + tagged.size() + " hp=" + p.getHealth() + " food=" + p.getFoodData().getFoodLevel() + " fps=" + Minecraft.getInstance().getFps());
        });
        if (shotName != null) shot(1, shotName);
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> {
            var left = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48), x -> x.getPersistentData().contains("jr_event"));
            System.out.println("SHOT AFTER " + id + " left=" + left.size());
        });
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doDaylightCycle false");
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "worldevent auto off");
            cmd(p, "time set noon");
            cmd(p, "weather clear");
            cmd(p, "tp @s 0.5 100 0.5");
        });
        server(60, p -> {
            var level = p.serverLevel();
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            cmd(p, "fill -24 " + (y - 1) + " -24 24 " + (y - 1) + " 24 grass_block");
            cmd(p, "fill -24 " + y + " -24 24 " + (y + 20) + " 24 air");
            p.teleportTo(level, .5, y, .5, 0, 15);
            ix = .5; iy = y; iz = .5;
        });
        server(20, p -> {
            var stack = GolemCore.of("cobblestone", 1);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
            var at = net.minecraft.core.BlockPos.containing(ix, iy - 1, iz + 4);
            stack.useOn(new net.minecraft.world.item.context.UseOnContext(p, net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(at.getCenter().add(.4, .5, -.4), net.minecraft.core.Direction.UP, at, false)));
        });
        look(2, 0, 20);
        golems("placed");
        shot(40, "g1_golem");
        server(5, p -> p.teleportTo(p.serverLevel(), ix, iy, iz + 4, 0, 40)); // stand right in it
        golems("stood_in");
        then(40, () -> {});
        golems("after");
        server(2, p -> System.out.println("SHOT PLAYERAT " + p.position()));
        server(5, p -> p.teleportTo(p.serverLevel(), ix, iy, iz, 0, 0));
        server(5, p -> { cmd(p, "time set 18000"); cmd(p, "worldevent start meteor_shower"); });
        look(2, -90, -32);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s00_meteor_shower");
        then(1, () -> System.out.println("SHOT FPS meteor_shower " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 6000"); cmd(p, "worldevent start sky_split"); });
        look(2, -90, -48);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(260, "s01_sky_split");
        then(1, () -> System.out.println("SHOT FPS sky_split " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 18000"); cmd(p, "worldevent start blood_moon"); });
        look(2, -73, -33);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s02_blood_moon");
        then(1, () -> System.out.println("SHOT FPS blood_moon " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 18000"); cmd(p, "worldevent start aurora"); });
        look(2, 0, -28);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s03_aurora");
        then(1, () -> System.out.println("SHOT FPS aurora " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 6000"); cmd(p, "worldevent start eclipse"); });
        look(2, -73, -42);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s04_eclipse");
        then(1, () -> System.out.println("SHOT FPS eclipse " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 18000"); cmd(p, "worldevent start great_comet"); });
        look(2, -105, -36);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s05_great_comet");
        then(1, () -> System.out.println("SHOT FPS great_comet " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 18000"); cmd(p, "worldevent start galaxy_night"); });
        look(2, 30, -42);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s06_galaxy_night");
        then(1, () -> System.out.println("SHOT FPS galaxy_night " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 13500"); cmd(p, "worldevent start sky_lanterns"); });
        look(2, 0, -12);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s07_sky_lanterns");
        then(1, () -> System.out.println("SHOT FPS sky_lanterns " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 6000"); cmd(p, "worldevent start sky_whales"); });
        look(2, -90, -30);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s08_sky_whales");
        then(1, () -> System.out.println("SHOT FPS sky_whales " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "time set 6000"); cmd(p, "worldevent start prism_sky"); });
        look(2, -6, -28);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(170, "s09_prism_sky");
        then(1, () -> System.out.println("SHOT FPS prism_sky " + Minecraft.getInstance().getFps()));
        server(2, p -> cmd(p, "worldevent stop"));
        then(80, () -> Minecraft.getInstance().options.hideGui = false);
        server(5, p -> { cmd(p, "time set noon"); cmd(p, "gamemode survival"); cmd(p, "difficulty normal");
            cmd(p, "effect give @s resistance 6000 3 true"); cmd(p, "effect give @s regeneration 6000 3 true"); });
        look(5, 0, 10);
        server(5, p -> cmd(p, "worldevent start colossi"));
        then(150, () -> {});
        server(2, p -> {
            var g = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(48), x -> x.getPersistentData().getString("jr_event").equals("colossi"));
            if (!g.isEmpty()) {
                var m = g.get(0);
                m.setNoAi(true);
                m.teleportTo(p.getX(), p.getY(), p.getZ() + 11);
                m.setYRot(180); m.yBodyRot = m.yHeadRot = 180;
            }
        });
        look(2, 0, -12);
        shot(30, "d_colossi");
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> { cmd(p, "worldevent stop"); cmd(p, "gamemode survival"); cmd(p, "time set noon"); });
        then(40, () -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        shot(20, "h0_inventory");
        then(2, () -> Minecraft.getInstance().setScreen(new GuideScreen(null)));
        shot(15, "h1_start");
        Object[][] pages = {{4, 0, "", "h2_golems"}, {11, 3, "", "h3_creatures"}, {13, 12, "", "h4_events"}, {0, 0, "ruby", "h5_search"}, {6, 0, "", "h6_gems"}, {9, 2, "", "h7_vault"}};
        for (Object[] pg : pages) {
            then(3, () -> ((GuideScreen) Minecraft.getInstance().screen).show((Integer) pg[0], (Integer) pg[1], (String) pg[2]));
            shot(10, (String) pg[3]);
        }
        then(2, () -> {
            System.out.println("SHOT GUIDE entries=" + Guide.entries().size());
            Minecraft.getInstance().setScreen(null);
        });
        server(5, p -> System.out.println("SHOT DONE hp=" + p.getHealth() + " deadOrAlive=" + p.isAlive()));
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
