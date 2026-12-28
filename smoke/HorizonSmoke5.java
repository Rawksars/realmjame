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

    private static void count(int delay, String label) {
        server(delay, p -> {
            int mobs = 0, frozen = 0;
            for (var e : p.serverLevel().getEntities().getAll())
                if (e instanceof net.minecraft.world.entity.Mob m && m.isAlive()) { mobs++; if (m.isNoAi()) frozen++; else if (label.equals("intro")) System.out.println("SHOT MOB " + m.getType().toShortString() + " " + m.blockPosition().toShortString()); }
            System.out.println("SHOT STATE " + label + " mobs=" + mobs + " frozen=" + frozen + " hp=" + p.getHealth() + " at=" + p.blockPosition().toShortString()
                    + " cam=" + Minecraft.getInstance().getCameraEntity().getType().toShortString() + " fps=" + Minecraft.getInstance().getFps());
        });
    }

    private static Vec3 eye(ServerPlayer p) {
        return SkyWorld.cyclone(p.serverLevel().getGameTime(), State.of(p.server).skyAt);
    }

    private static void toward(Vec3 from, Vec3 to) {
        aim = true;
        yaw = (float) Math.toDegrees(Math.atan2(-(to.x - from.x), to.z - from.z));
        pitch = (float) -Math.toDegrees(Math.atan2(to.y - from.y, Math.hypot(to.x - from.x, to.z - from.z)));
    }

    private static void sky(int delay, String label) {
        server(delay, p -> {
            Vec3 e = eye(p);
            System.out.println("SHOT STATE " + label + " dim=" + p.level().dimension().location() + " at=" + p.blockPosition().toShortString()
                    + " torn=" + State.of(p.server).torn.size() + " eyeDist=" + (int) Math.hypot(p.getX() - e.x, p.getZ() - e.z)
                    + " hp=" + p.getHealth() + " fps=" + Minecraft.getInstance().getFps());
        });
    }

    /** stand a way off from the parasite and look at it */
    private static void hunt(int delay, double back) {
        server(delay, p -> {
            Vec3 e = eye(p), head = SkyWorld.parasite(p.serverLevel().getGameTime() + 40, e);
            Vec3 mid = SkyWorld.parasite(p.serverLevel().getGameTime() - 100, e);
            Vec3 out = mid.subtract(e).multiply(1, 0, 1).normalize();
            Vec3 at = head.add(mid).scale(.5).add(out.scale(back)).add(0, 25, 0);
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, 0, 0);
            toward(at.add(0, 1.6, 0), head.add(mid).scale(.5));
        });
    }

    /** face to face with it */
    private static void meet(int delay, double back) {
        server(delay, p -> {
            Vec3 e = eye(p);
            long now = p.serverLevel().getGameTime() + 30;
            Vec3 head = SkyWorld.parasite(now, e), ahead = head.subtract(SkyWorld.parasite(now - 30, e)).normalize();
            Vec3 side = new Vec3(-ahead.z, 0, ahead.x).normalize();
            Vec3 at = head.add(ahead.scale(back)).add(side.scale(back * .45)).add(0, 12, 0);
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z, 0, 0);
            toward(at.add(0, 1.6, 0), head.add(ahead.scale(8)));
        });
    }

    private static void at(int delay, double dx, double dy, double dz, float yw, float pt) {
        command(delay, "tp @s " + (SkylariaMap.X + dx) + " " + (SkylariaMap.Y + dy) + " " + (SkylariaMap.Z + dz));
        look(2, yw, pt);
    }

    private static int aeros(ServerPlayer p) {
        int n = 0;
        for (var s : p.getInventory().items) if (s.is(SkyGear.AERO.get())) n += s.getCount();
        return n;
    }

    private static void note(int delay, String label) {
        server(delay, p -> {
            var folk = p.serverLevel().getEntitiesOfClass(SkyFolk.class, new net.minecraft.world.phys.AABB(p.blockPosition()).inflate(200));
            System.out.println("SHOT STATE " + label + " folk=" + folk.size() + " aeros=" + aeros(p) + " lvl=" + p.experienceLevel + " maxhp=" + p.getMaxHealth()
                    + " boons=" + p.getPersistentData().getCompound("lh_boons") + " at=" + p.blockPosition().toShortString() + " hp=" + p.getHealth()
                    + " fps=" + Minecraft.getInstance().getFps() + " inv=" + p.getInventory().items.stream().filter(q -> !q.isEmpty()).map(q -> q.getCount() + "x" + q.getItem()).toList());
        });
    }

    private static void dig(int delay, int dx, int dy, int dz, String label) {
        server(delay, p -> {
            var q = new net.minecraft.core.BlockPos(SkylariaMap.X + dx, SkylariaMap.Y + dy, SkylariaMap.Z + dz);
            var was = p.serverLevel().getBlockState(q);
            boolean done = p.gameMode.destroyBlock(q);
            System.out.println("SHOT STATE dig " + label + " " + was.getBlock() + " broke=" + done + " now=" + p.serverLevel().getBlockState(q).getBlock());
        });
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        command(2, "horizon auto off");
        command(5, "gamemode creative");
        command(20, "horizon skylaria");
        then(200, () -> {});
        at(2, 0, 80, 150, 180, 30);
        shot(100, "v0_over");
        at(2, -130, 55, -20, -100, 22);
        shot(60, "v1_side");
        at(2, 0, 9, 4, 180, -22);
        shot(60, "v2_goddess");
        at(2, 12, 8, -12, 215, 8);
        shot(40, "v3_market");
        at(2, -34, 8, 8, 100, 8);
        shot(40, "v4_grove");
        at(2, 36, 7, 6, -95, 8);
        shot(40, "v5_mine");
        at(2, 0, 12, 36, 0, 22);
        shot(40, "v6_yard");
        at(2, -40, 14, 30, 45, 28);
        shot(40, "v7_docks");
        at(2, 4, 2, 51, 195, 5);
        shot(40, "v8_folk");
        note(1, "arrived");
        // counters
        server(5, p -> SkylariaLife.open(p, 1));
        shot(20, "s0_smith");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        server(2, p -> SkylariaLife.open(p, 5));
        shot(20, "s1_delve");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        server(2, p -> {
            SkylariaLife.pay(p, 200);
            SkylariaLife.deal(p, 1, 0);
            SkylariaLife.deal(p, 4, 0);
            p.giveExperienceLevels(13);
            for (int i = 0; i < 6; i++) SkylariaLife.bless(p);
        });
        note(30, "bought");
        // work
        command(5, "gamemode survival");
        at(2, -58, 2, -10, 90, 0);
        dig(20, -58, 3, -12, "log");
        dig(2, -50, 0, 0, "path");
        note(200, "worked");
        dig(1, -58, 3, -12, "regrown");
        // bout
        at(2, 0, 2, 50, 0, 10);
        server(20, p -> { p.setInvulnerable(true); SkylariaLife.deal(p, 6, 0); });
        shot(30, "b0_bout");
        server(2, p -> { for (var e : p.serverLevel().getEntities().getAll()) if (e instanceof net.minecraft.world.entity.Mob m && m.getPersistentData().getBoolean("lh_sprite"))
            m.hurt(p.damageSources().playerAttack(p), 9999); });
        note(30, "bout");
        // the pier and the fish
        command(2, "gamemode creative");
        at(5, -84.5, 2, 84.5, 45, 8);
        server(5, p -> { p.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(SkyGear.ROD.get())); p.getInventory().selected = 0; });
        server(20, p -> SkylariaLife.cast(p));
        for (int k = 0; k < 12; k++) {
            int n = k;
            server(18, p -> {
                var fish = p.serverLevel().getEntitiesOfClass(SkyFish.class, new net.minecraft.world.phys.AABB(p.blockPosition()).inflate(50));
                if (!fish.isEmpty()) { System.out.println("SHOT STATE fish " + n + " kind=" + fish.get(0).kind() + " d=" + (int) fish.get(0).position().distanceTo(p.position()));
                    if (fish.get(0).position().distanceTo(p.position()) < 10) SkylariaLife.cast(p); }
            });
            shot(1, "f" + k + "_fish");
        }
        note(1, "fished");
        server(2, p -> {
            var at = p.blockPosition().below();
            var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            for (var item : new net.minecraft.world.item.Item[]{net.minecraft.world.item.Items.DIAMOND_PICKAXE, SkyGear.NOVICE_PICKAXE.get(), SkyGear.PICKAXE.get()}) {
                p.getInventory().setItem(8, new ItemStack(item)); p.getInventory().selected = 8;
                System.out.println("SHOT STATE speed " + item + " " + p.getDigSpeed(stone, at));
            }
            p.getInventory().selected = 0;
        });
        // the sail
        at(5, 0, 70, 130, 180, 15);
        server(2, p -> { cmd(p, "gamemode survival"); p.setInvulnerable(true); p.getInventory().setItem(0, new ItemStack(SkyGear.GLIDER.get())); p.getInventory().selected = 0; });
        see(2, CameraType.THIRD_PERSON_BACK);
        shot(30, "g0_glide");
        note(40, "glide");
        see(2, CameraType.FIRST_PERSON);
        // by night, and from where you began
        command(2, "gamemode creative");
        command(2, "time set 18000");
        at(10, 30, 30, 90, 160, 18);
        shot(60, "n0_night");
        command(5, "time set 6000");
        command(2, "horizon titan sky");
        look(2, -36, -6);
        shot(80, "n1_beacon");
    }

    private static int waiting = -1;

    private static void waitFor(int attack) { waiting = attack; }

    /** turn toward whatever the hand is doing */
    private static void face() {
        try {
            var from = CrownClient.class.getDeclaredField("from");
            from.setAccessible(true);
            double a = (double) from.get(null);
            var p = Minecraft.getInstance().player;
            var at = Crown.palm(a);
            aim = true;
            yaw = (float) Math.toDegrees(Math.atan2(-(at.x - p.getX()), at.z - p.getZ()));
            pitch = -14;
        } catch (Exception x) { System.out.println("SHOT FAIL " + x); }
    }

    private static boolean attacking(int kind) {
        try {
            var f = CrownClient.class.getDeclaredField("attack");
            f.setAccessible(true);
            var g = CrownClient.class.getDeclaredField("age");
            g.setAccessible(true);
            return (int) f.get(null) == kind && (int) g.get(null) < 12;
        } catch (Exception x) { return true; }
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
                && !(mc.screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen)
                && !(mc.screen instanceof SkylariaClient.Shop)) return;
        if (mc.player.getAbilities().mayfly) { mc.player.getAbilities().flying = true; }
        if (aim) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yBodyRot = yaw;
            mc.player.yHeadRot = yaw;
        }
        drive();
        if (waiting >= 0) {
            if (!attacking(waiting)) return;
            waiting = -1;
        }
        if (index >= steps.size()) { mc.stop(); return; }
        if (++t >= steps.get(index).delay()) { t = 0; steps.get(index++).run().run(); }
    }
}
