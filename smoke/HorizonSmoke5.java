package com.james.horizon;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = LastHorizon.ID, value = Dist.CLIENT)
public class HorizonSmoke5 {
    private static boolean started;
    private static int wait, index, t;
    private static float yaw, pitch;
    private static boolean aim = true;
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
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4), c);
    }

    private static void command(int delay, String c) { server(delay, p -> cmd(p, c)); }

    private static void shot(int delay, String name) {
        then(delay, () -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
            System.out.println("SHOT " + name);
        });
    }

    private static void report(int delay, String label) {
        server(delay, p -> {
            State s = State.of(p.server);
            int raiders = 0;
            for (var e : p.serverLevel().getEntities().getAll()) if (e instanceof Raider) raiders++;
            System.out.println("SHOT STATE " + label + " active=" + s.active + " progress=" + s.progress + " extra=" + s.extra
                    + " raid=" + s.raid + " raidTicks=" + s.raidTicks + " bomb=" + s.raidBomb.toShortString() + " raiders=" + raiders
                    + " dead=" + s.dead + " dim=" + p.level().dimension().location() + " items=" + p.getInventory().items.stream()
                    .filter(i -> !i.isEmpty()).map(i -> i.getItem().toString()).toList() + " hp=" + p.getHealth());
        });
    }

    private static void look(int delay, float y, float x) { then(delay, () -> { aim = true; yaw = y; pitch = x; }); }

    private static void gui(boolean shown) { then(1, () -> Minecraft.getInstance().options.hideGui = !shown); }

    private static void tp(int delay, double x, double y, double z) { command(delay, "tp @s " + x + " " + y + " " + z); }

    private static void call(String name, ServerPlayer p, Object... extra) {
        try {
            for (var m : Shadow.class.getDeclaredMethods()) if (m.getName().equals(name)) {
                m.setAccessible(true);
                Object[] args = new Object[1 + extra.length];
                args[0] = p.server;
                System.arraycopy(extra, 0, args, 1, extra.length);
                m.invoke(null, args);
            }
        } catch (Exception x) { System.out.println("SHOT FAIL " + x); x.printStackTrace(); }
    }

    private static void slabs(int delay, String label) {
        server(delay, p -> {
            int n = 0;
            for (var q : net.minecraft.core.BlockPos.betweenClosed(-14, 180, -14, 14, 180, 16))
                if (p.serverLevel().getBlockState(q).is(net.minecraft.world.level.block.Blocks.SMOOTH_STONE)) n++;
            System.out.println("SHOT STAGE " + label + " " + n + " hp=" + p.getHealth());
        });
    }

    private static void views(int delay, String label) {
        server(delay, p -> {
            try {
                var f = Director.class.getDeclaredField("views");
                f.setAccessible(true);
                var v = ((java.util.Map<?, ?>) f.get(null)).get(p.getUUID());
                var shown = v.getClass().getDeclaredField("shown");
                shown.setAccessible(true);
                var g = (Land.Grid) shown.get(v);
                var nf = v.getClass().getDeclaredField("next");
                nf.setAccessible(true);
                var nx = (Land.Grid) nf.get(v);
                System.out.println("SHOT NEXT " + label + " " + (nx == null ? "none" : nx.centerX + "," + nx.centerZ + " sketched=" + nx.sketched + " ready=" + nx.ready));
                System.out.println("SHOT VIEW " + label + " player=" + p.blockPosition().toShortString() + " window="
                        + (g == null ? "none" : g.centerX + "," + g.centerZ) + " built=" + State.of(p.server).built);
            } catch (Exception x) { System.out.println("SHOT FAIL " + x); }
        });
    }

    private static void where(int delay, String label) {
        server(delay, p -> System.out.println("SHOT STATE " + label + " dim=" + p.level().dimension().location() + " at=" + p.blockPosition().toShortString()
                + " flying=" + p.getAbilities().flying + " gravity=" + p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY)));
    }

    private static void toCity(ServerPlayer p) {
        for (int r = 0; r < 120; r++)
            for (int lx = -r; lx <= r; lx++)
                for (int lz = -r; lz <= r; lz++) {
                    if (Math.max(Math.abs(lx), Math.abs(lz)) != r || City.lot(lx, lz) == null) continue;
                    if (City.lot(lx + 2, lz) == null || City.lot(lx - 2, lz) == null || City.lot(lx, lz + 2) == null) continue;
                    var terra = p.server.getLevel(Director.TERRA);
                    terra.getChunk((lx * City.LOT) >> 4, (lz * City.LOT) >> 4);
                    int y = terra.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, lx * City.LOT, lz * City.LOT);
                    if (terra.getBlockState(new net.minecraft.core.BlockPos(lx * City.LOT, y - 1, lz * City.LOT)).getFluidState().isEmpty()) {
                        cityX = lx * City.LOT; cityY = y; cityZ = lz * City.LOT;
                        System.out.println("SHOT CITY " + cityX + " " + cityY + " " + cityZ);
                        p.teleportTo(terra, cityX, cityY + 45, cityZ, 0, 20);
                        return;
                    }
                }
    }

    private static volatile int cityX, cityY, cityZ;

    private static void mob(ServerPlayer p, net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type, double x, double y, double z) {
        var m = type.spawn(p.serverLevel(), net.minecraft.core.BlockPos.containing(x, y, z), net.minecraft.world.entity.MobSpawnType.EVENT);
        if (m != null) { m.setNoAi(true); m.setYRot(0); m.yBodyRot = 0; m.yHeadRot = 0; }
    }

    private static volatile net.minecraft.core.BlockPos broke;

    /** find a block of this kind near a point and stand a few steps off, looking at it */
    private static void seek(ServerPlayer p, net.minecraft.world.level.block.Block want, int low, int high, boolean air) {
        var level = p.serverLevel();
        var at = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int r = 0; r < 240; r += 3)
            for (int dx = -r; dx <= r; dx += 3)
                for (int dz = -r; dz <= r; dz += 3) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    var chunk = level.getChunk(dx >> 4, dz >> 4);
                    for (int y = low; y <= high; y += 2)
                        if (chunk.getBlockState(at.set(dx, y, dz)).is(want)) {
                            System.out.println("SHOT FOUND " + want + " " + at.toShortString());
                            p.teleportTo(level, dx - 17.5, y + 11, dz - 17.5, -45, 24);
                            return;
                        }
                }
        System.out.println("SHOT MISSING " + want);
    }

    private static void cave(ServerPlayer p) {
        var level = p.serverLevel();
        for (int x = 80; x < 400; x += 3)
            for (int z = 80; z < 200; z += 3) {
                var chunk = level.getChunk(x >> 4, z >> 4);
                for (int y = 20; y < 50; y += 2) {
                    boolean room = true;
                    for (int k = 0; k < 9 && room; k++) room = chunk.getBlockState(new net.minecraft.core.BlockPos(x, y + k % 3, z)).isAir();
                    if (!room || !chunk.getBlockState(new net.minecraft.core.BlockPos(x, y + 4, z)).isAir()) continue;
                    System.out.println("SHOT CAVE " + x + " " + y + " " + z);
                    p.teleportTo(level, x + .5, y, z + .5, 0, 0);
                    return;
                }
            }
        System.out.println("SHOT MISSING cave");
    }

    private static void say(String w) { System.out.println("SHOT NOTE " + w); }

    private static void see(int delay, CameraType type) { then(delay, () -> Minecraft.getInstance().options.setCameraType(type)); }

    private static void hud(int delay, boolean on) { then(delay, () -> Minecraft.getInstance().options.hideGui = !on); }

    private static void key(int delay, String which, boolean down) {
        then(delay, () -> {
            var o = Minecraft.getInstance().options;
            (which.equals("up") ? o.keyUp : which.equals("sneak") ? o.keyShift : which.equals("jump") ? o.keyJump : o.keyLeft).setDown(down);
        });
    }

    private static void where(int delay, String tag) {
        then(delay, () -> {
            var p = Minecraft.getInstance().player;
            say(tag + " at=" + String.format("%.1f %.1f %.1f", p.getX(), p.getY(), p.getZ()) + " holding=" + Climb.holding
                    + " grip=" + (int) Climb.grip + " hp=" + p.getHealth() + " dim=" + p.level().dimension().location());
        });
    }

    private static ItemStack item(String n) {
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(LastHorizon.ID, n)));
    }

    private static void wear(int delay, String m) {
        server(delay, p -> {
            p.setItemSlot(EquipmentSlot.HEAD, item(m + "_helmet"));
            p.setItemSlot(EquipmentSlot.CHEST, item(m + "_chestplate"));
            p.setItemSlot(EquipmentSlot.LEGS, item(m + "_leggings"));
            p.setItemSlot(EquipmentSlot.FEET, item(m + "_boots"));
            p.getInventory().selected = 0;
            p.getInventory().setItem(0, item(m.equals("bloodstone") ? m + "_katana" : m + "_sword"));
            p.setItemSlot(EquipmentSlot.OFFHAND, item(m.equals("bloodstone") ? m + "_war_axe" : m + "_pickaxe"));
        });
    }

    private static void toWalker(double dist, double height) {
        server(10, p -> {
            var it = Titan.walker(p.serverLevel().getGameTime(), 0, 0);
            p.teleportTo(p.serverLevel(), it.x - dist, height, it.z, -90, 0);
            say("walker at " + it);
        });
        look(1, -90, height > 150 ? -8 : -24);
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule keepInventory true");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        command(2, "horizon auto off");
        command(2, "gamemode creative");
        at(0.5, 180, 0.5, 180, 8);
        hud(1, false);
        for (String m : Deep.METALS) {
            wear(10, m);
            see(2, CameraType.THIRD_PERSON_FRONT);
            look(1, 165, 6);
            shot(40, "a_" + m + "_front");
            see(2, CameraType.THIRD_PERSON_BACK);
            look(1, 215, 6);
            shot(20, "a_" + m + "_back");
        }
        see(1, CameraType.FIRST_PERSON);
        hud(1, true);
        for (String m : Deep.METALS) {
            wear(2, m);
            shot(20, "h_" + m);
        }
        hud(2, false);

        // the Walker on the horizon, from the ground and from high up
        server(20, p -> { State s = State.of(p.server); s.fused = true; s.setDirty(); cmd(p, "horizon corrupted"); });
        command(40, "effect give @s minecraft:night_vision 999 0 true");
        toWalker(330, 100);
        shot(160, "w_ground");
        toWalker(330, 175);
        shot(100, "w_mid");
        toWalker(330, 260);
        shot(100, "w_high");

        // a cave
        server(10, p -> {
            var level = p.serverLevel();
            for (int i = 0; i < 4000; i++) {
                int x = 200 + (i % 60) * 3, z = 100 + (i / 60) * 3;
                level.getChunk(x >> 4, z >> 4);
                int run = 0;
                for (int y = 20; y < 55; y++) {
                    run = level.getBlockState(new net.minecraft.core.BlockPos(x, y, z)).isAir() ? run + 1 : 0;
                    if (run == 9) {
                        p.teleportTo(level, x + .5, y - 5, z + .5, 0, 0);
                        say("cave " + x + " " + y + " " + z);
                        return;
                    }
                }
            }
        });
        look(1, 0, 0);
        shot(100, "c_cave_a");
        look(1, 130, 10);
        shot(30, "c_cave_b");

        // the Walker itself, from outside
        command(10, "horizon titan climb");
        command(20, "gamemode creative");
        at(0.5, 330, -330, 0, -12);
        shot(200, "t_back");
        at(-250, 520, -250, -45, 8);
        shot(120, "t_quarter");
        at(0.5, 700, 210, 180, 8);
        shot(120, "t_face");
        at(0.5, 120, 260, 180, -22);
        shot(120, "t_feet");

        // the climb, by hand
        command(5, "effect clear @s");
        command(5, "gamemode survival");
        command(5, "effect give @s minecraft:resistance 999 4 true");
        command(5, "horizon titan climb");
        look(30, 0, -15);
        hud(1, true);
        where(20, "start");
        shot(20, "k_start");
        key(5, "up", true);
        where(100, "climb1");
        shot(1, "k_climb1");
        see(1, CameraType.THIRD_PERSON_BACK);
        look(1, 25, 10);
        shot(10, "k_third");
        for (int i = 2; i < 9; i++) where(60, "climb" + i);
        key(1, "up", false);
        see(1, CameraType.FIRST_PERSON);
        look(1, 0, -10);
        for (int i = 0; i < 6; i++) { key(20, "sneak", true); where(80, "grip" + i); key(1, "sneak", false); }
        for (int y : new int[]{300, 420, 600}) {
            server(5, p -> p.teleportTo(p.serverLevel(), TitanShape.routeX(y), y, TitanShape.hang(y), 0, 0));
            where(20, "placed" + y);
            key(1, "up", true);
            where(100, "after" + y);
            shot(1, "k_" + y);
            see(1, CameraType.THIRD_PERSON_BACK);
            look(1, 40, 15);
            shot(8, "k_third_" + y);
            see(1, CameraType.FIRST_PERSON);
            look(1, 0, -10);
            key(1, "up", false);
        }
        server(5, p -> p.teleportTo(p.serverLevel(), TitanShape.routeX(744), 744, TitanShape.hang(744), 0, 0));
        key(2, "up", true);
        for (int i = 0; i < 6; i++) where(25, "top" + i);
        shot(1, "k_top");
        key(1, "up", false);
        look(1, 0, 10);
        shot(40, "k_crown");

        // inside, and fight whatever is in there
        command(10, "difficulty hard");
        command(10, "horizon titan inside");
        command(5, "gamemode survival");
        wear(5, "astralith");
        look(5, 180, 0);
        shot(100, "i_in");
        for (int i = 0; i < 60; i++) {
            int n = i;
            server(12, p -> {
                if (n % 20 == 19) wear0(p, n < 30 ? "bloodstone" : "nexium");
                var mobs = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(70));
                if (!mobs.isEmpty()) {
                    var m = mobs.get(0);
                    var to = p.position().add(p.getLookAngle().x * 2.5, 0, p.getLookAngle().z * 2.5);
                    m.teleportTo(to.x, to.y, to.z);
                    if (n % 6 < 4) { p.attack(m); }
                    if (n % 6 == 4) p.getMainHandItem().use(p.serverLevel(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
                }
                if (n % 10 == 9) say("fight " + n + " mobs=" + mobs.size() + " hp=" + p.getHealth());
                p.setHealth(p.getMaxHealth());
                p.getFoodData().setFoodLevel(20);
            });
            if (n % 12 == 6) shot(1, "i_fight" + n / 12);
        }
        command(5, "gamemode creative");
        command(5, "effect give @s minecraft:night_vision 999 0 true");
        for (int[] v : new int[][]{{0, 130, 55, 180, 8}, {45, 140, 0, 90, 15}}) {
            at(Realms.TitanBody.INSIDE + v[0] + .5, v[1], v[2] + .5, v[3], v[4]);
            shot(80, "i_view" + v[0]);
        }
    }

    private static void wear0(ServerPlayer p, String m) {
        p.getInventory().setItem(p.getInventory().selected, item(m.equals("bloodstone") ? m + "_katana" : m + "_sword"));
    }

    private static void at(double x, double y, double z, float yaw, float pitch) {
        server(5, p -> p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch));
        look(2, yaw, pitch);
    }

    private static void story() {
        // an island comes down, watched from the side
        command(5, "gamemode creative");
        server(20, p -> {
            var level = p.serverLevel();
            for (int i = 1; i < 6; i++)
                for (int j = -3; j < 6; j++) {
                    var is = CorruptGen.island(i, j);
                    if (is == null || is.r() > 24 || Math.hypot(is.x(), is.z()) < 120 || GreatCity.near((int) is.x(), (int) is.z()) < 220) continue;
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(level, is.x() - 46, 122, is.z(), -90, -25);
                    System.out.println("SHOT ISLAND at " + is);
                    Director.later(200, () -> System.out.println("SHOT ISLAND drop=" + FallingIsland.drop(level, p)));
                    return;
                }
        });
        look(5, -90, -28);
        gui(false);
        shot(180, "s_island_hang");
        for (int i = 0; i < 8; i++) {
            int n = i;
            shot(28, "s_island_" + n);
            server(1, p -> p.serverLevel().getEntities(Content.ISLAND.get(), e -> true)
                    .forEach(e -> System.out.println("SHOT ISLANDAT " + n + " at=" + e.blockPosition().toShortString() + " y=" + e.getY() + " age=" + e.age())));
        }
        look(1, -90, 30);
        shot(100, "s_island_crater");
    }

    private static void look0(State s) {
        yaw = -s.azimuth;
        pitch = -22;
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
        // confirm the "experimental settings" style screens if the dimensions raise one
        if (mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen && ++wait % 20 == 0)
            for (var c : mc.screen.children()) if (c instanceof net.minecraft.client.gui.components.Button b) { b.onPress(); break; }
        if (mc.player == null || mc.level == null || !ready) return;
        if (mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen)
                && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen)
                && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)) return;
        if (mc.player.getAbilities().mayfly) { mc.player.getAbilities().flying = true; }
        if (aim) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yBodyRot = yaw;
            mc.player.yHeadRot = yaw;
        }
        if (index >= steps.size()) { mc.stop(); return; }
        if (++t >= steps.get(index).delay()) { t = 0; steps.get(index++).run().run(); }
    }
}
