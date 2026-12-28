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

import net.minecraft.world.phys.Vec3;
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

    private static void pos(int delay, String tag) {
        then(delay, () -> {
            var p = Minecraft.getInstance().player;
            say(tag + " at=" + String.format("%.1f %.1f %.1f", p.getX(), p.getY(), p.getZ()) + " holding=" + Climb.holding + " h=" + (int) Climb.h + " u=" + (int) Climb.u
                    + " hp=" + p.getHealth() + " dim=" + p.level().dimension().location());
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

    private static void walkIn(String tag) {
        server(10, p -> cmd(p, "horizon corrupted"));
        // stand well outside its reach first, then step into it, as a player walking up would
        server(60, p -> p.teleportTo(p.serverLevel(), Titan.REST.x + 90, 160, Titan.REST.z, 90, 0));
        pos(30, tag + "_outside");
        server(5, p -> p.teleportTo(p.serverLevel(), Titan.REST.x + 40, 160, Titan.REST.z, 90, 0));
        pos(60, tag + "_walked_in");
    }

    private static void chapterNote(String tag) {
        server(5, p -> say(tag + " chapter=" + State.of(p.server).chapter + " dim=" + p.level().dimension().location() + " at=" + p.blockPosition().toShortString() + " hp=" + p.getHealth()));
    }

    private static volatile boolean auto;
    private static int autoTicks, drops;
    private static boolean was;

    /** play the climb: forward, weaving side to side and dashing now and then, sneaking through each shudder */
    private static void drive() {
        var mc = Minecraft.getInstance();
        if (!auto || mc.player == null || mc.level == null) return;
        long t = mc.level.getGameTime() % TitanShape.SHUDDER;
        boolean hold = t >= TitanShape.SHAKE - 12 && t < TitanShape.SHAKE + 40;
        mc.options.keyShift.setDown(hold);
        mc.options.keyUp.setDown(!hold);
        mc.options.keyLeft.setDown(!hold && autoTicks / 70 % 2 == 0);
        mc.options.keyRight.setDown(!hold && autoTicks / 70 % 2 == 1);
        mc.options.keyJump.setDown(!hold && autoTicks % 50 < 2);
        if (was && !Climb.holding && mc.level.dimension() == Gaia.CORRUPTED) System.out.println("SHOT NOTE DROP " + (++drops) + " h=" + (int) Climb.h);
        was = Climb.holding;
        if (++autoTicks % 150 == 0) System.out.println("SHOT NOTE auto h=" + (int) Climb.h + " u=" + (int) Climb.u + " holding=" + Climb.holding
                + " coming=" + Climb.falling.size() + " hp=" + mc.player.getHealth() + " dim=" + mc.level.dimension().location() + " fps=" + mc.getFps());
    }

    private static void stop(int delay) {
        then(delay, () -> {
            auto = false;
            var o = Minecraft.getInstance().options;
            for (var k : new net.minecraft.client.KeyMapping[]{o.keyUp, o.keyShift, o.keyLeft, o.keyRight, o.keyJump}) k.setDown(false);
        });
    }

    private static void waitFor(java.util.function.BooleanSupplier done) {
        then(1, new Runnable() { int n; public void run() {
            if (!done.getAsBoolean() && ++n < 4000) steps.add(index, new Step(1, this));
        } });
    }

    private static void standOff(int delay, double back, double side, double up, float tilt, boolean front) {
        server(delay, p -> {
            State s = State.of(p.server);
            Gait g = Gait.at(p.serverLevel().getGameTime(), s.chapter, s.wakeAt, s.wakeX, s.wakeZ);
            Vec3 at = g.world(new Vec3(side, up, front ? back : -back));
            float face = g.yaw() + (front ? 180 : 0);
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, face, tilt);
            aim = true;
            yaw = face;
            pitch = tilt;
        });
    }

    private static void movie(String name, String which, int[] ats) {
        command(20, "horizon cine " + which);
        int last = 0;
        for (int i = 0; i < ats.length; i++) {
            shot(Math.max(1, ats[i] - last), name + "_" + ats[i]);
            last = ats[i];
        }
        waitFor(() -> !Cine.showing());
    }

    private static void bird(String tag) {
        then(1, () -> {
            var p = Minecraft.getInstance().player;
            var b = BirdFlight.mount();
            say(tag + " riding=" + (b != null) + (b == null ? "" : " speed=" + String.format("%.2f", b.speed) + " charges=" + b.charges + " climb=" + (int) b.climb)
                    + " at=" + p.blockPosition().toShortString() + " hp=" + p.getHealth() + " fps=" + Minecraft.getInstance().getFps());
        });
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "horizon auto off");
        command(2, "difficulty peaceful");
        command(2, "gamemode survival");
        server(5, p -> { State s = State.of(p.server); s.fused = true; s.setDirty(); cmd(p, "horizon titan sky"); });
        then(60, () -> {});
        look(2, 0, 4);
        then(100, () -> {});
        shot(120, "a_voice_1");
        shot(240, "a_voice_2");
        shot(230, "a_voice_3");
        then(400, () -> {});
        // the birds that live there
        server(20, p -> {
            var list = p.serverLevel().getEntitiesOfClass(Bird.class, p.getBoundingBox().inflate(200));
            say("wild birds=" + list.size());
        });
        server(5, p -> {
            var level = p.serverLevel();
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 0, 0);
            for (var b : level.getEntitiesOfClass(Bird.class, p.getBoundingBox().inflate(200))) b.discard();
            p.teleportTo(level, .5, y, .5, 0, 8);
            for (int i = 0; i < 4; i++) {
                var b = Flock.make(level, new Vec3(-7.5 + i * 5, y + .2, 9.5), new int[]{0, 1, 3, 4}[i]);
                b.setNoAi(true);
                b.setYRot(180 + (i - 1.5f) * 25);
                b.yBodyRot = b.yHeadRot = b.getYRot();
            }
        });
        look(2, 0, 2);
        gui(false);
        shot(60, "b_birds");
        gui(true);
        server(5, p -> {
            var level = p.serverLevel();
            var all = level.getEntitiesOfClass(Bird.class, p.getBoundingBox().inflate(60));
            all.forEach(Bird::discard);
            var b = Flock.make(level, p.position().add(0, 0, 4), 1);
            var meat = new ItemStack(net.minecraft.world.item.Items.APPLE, 8);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, meat);
            for (int i = 0; i < 3; i++) p.interactOn(b, net.minecraft.world.InteractionHand.MAIN_HAND);
            say("fed: trust=" + b.trust() + " mine=" + b.owns(p));
            b.discard();
        });
        // run off the edge
        server(20, p -> p.teleportTo(p.serverLevel(), 46.5, 214, .5, -90, 10));
        look(1, -90, 10);
        shot(30, "c_fall");
        shot(20, "c_swoop");
        waitFor(() -> BirdFlight.mount() != null);
        bird("caught");
        shot(40, "c_riding");
        look(1, -125, 0);
        key(1, "jump", true);
        then(40, () -> {});
        bird("flapping");
        key(1, "jump", false);
        look(1, -125, 45);
        then(30, () -> {});
        bird("dived");
        look(1, -125, -20);
        shot(20, "d_climb");
        bird("climbing");
        then(1, () -> Minecraft.getInstance().options.keySprint.setDown(true));
        shot(12, "d_charge");
        bird("charged");
        then(1, () -> Minecraft.getInstance().options.keySprint.setDown(false));
        // through a ring
        server(10, p -> {
            for (int i = 1; i < 8; i++)
                for (int k = -7; k < 8; k++) {
                    double[] r = SkyWorld.ring(i, k);
                    if (r == null || SkyWorld.rock(i, k) == null) continue;
                    float face = (float) Math.toDegrees(r[3]);
                    Vec3 dir = Vec3.directionFromRotation(0, face);
                    var b = p.getVehicle();
                    if (b != null) { b.teleportTo(r[0] - dir.x * 40, r[1] - 1.5, r[2] - dir.z * 40); p.connection.send(new net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket(b)); }
                    aim = true; yaw = face; pitch = 0;
                    say("ring at " + (int) r[0] + " " + (int) r[1] + " " + (int) r[2]);
                    return;
                }
        });
        shot(8, "e_ring");
        for (int i = 0; i < 9; i++) { then(8, () -> {}); then(1, () -> { var b = BirdFlight.mount(); if (b != null) say("ringrun boosted=" + b.boosted + " speed=" + String.format("%.2f", b.speed) + " at=" + b.blockPosition().toShortString()); }); }
        bird("after_ring");
        // dive off and be caught again
        key(1, "sneak", true);
        then(6, () -> {});
        key(1, "sneak", false);
        bird("dived_off");
        waitFor(() -> BirdFlight.mount() != null);
        bird("recaught");
        // the cyclone, from afar and from within
        command(5, "gamemode creative");
        server(10, p -> { p.stopRiding(); p.getAbilities().flying = true; p.onUpdateAbilities(); State st = State.of(p.server); st.skyAt = p.serverLevel().getGameTime(); st.setDirty();
            Vec3 c = SkyWorld.cyclone(0, 0); float face = (float) Math.toDegrees(Math.atan2(-c.x, c.z));
            p.teleportTo(p.serverLevel(), .5, 240, .5, face, -2); aim = true; yaw = face; pitch = -2; });
        shot(80, "f_cyclone_horizon");
        command(5, "horizon cyclone");
        server(10, p -> { p.stopRiding(); p.getAbilities().flying = true; p.onUpdateAbilities(); });
        server(10, p -> {
            Vec3 c = SkyWorld.cyclone(p.serverLevel().getGameTime(), -10_000_000);
            float face = (float) Math.toDegrees(Math.atan2(-c.x, c.z));
            p.teleportTo(p.serverLevel(), .5, 240, .5, face, -2);
            aim = true; yaw = face; pitch = -2;
        });
        shot(80, "f_cyclone_far");
        for (String[] view : new String[][]{{"660", "f_cyclone_near"}, {"345", "f_cyclone_wall"}, {"150", "f_cyclone_eye"}}) {
            server(5, p -> {
                Vec3 c = SkyWorld.cyclone(p.serverLevel().getGameTime(), -10_000_000);
                Vec3 to = new Vec3(c.x, 0, c.z).normalize();
                double back = Double.parseDouble(view[0]);
                p.teleportTo(p.serverLevel(), c.x - to.x * back, 230, c.z - to.z * back, yaw, -2);
            });
            shot(100, view[1]);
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
    public static void deaths(net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) System.out.println("SHOT DEATH " + e.getSource().getMsgId() + " by " + e.getSource().getEntity() + " at " + p.blockPosition().toShortString());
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
        drive();
        if (index >= steps.size()) { mc.stop(); return; }
        if (++t >= steps.get(index).delay()) { t = 0; steps.get(index++).run().run(); }
    }
}
