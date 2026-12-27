package com.james.horizon;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.level.ServerPlayer;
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

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        command(2, "weather clear 1000000");
        command(2, "horizon auto off");
        server(40, p -> { State s = State.of(p.server); s.fused = true; s.setDirty(); cmd(p, "horizon corrupted"); });
        command(20, "gamemode spectator");
        gui(false);
        server(100, p -> seek(p, Deep.HEART_CRYSTAL.get(), 60, 100, true));
        shot(400, "d_heart");
        server(5, p -> seek(p, Deep.TECH.get(), 60, 95, true));
        shot(400, "d_machine");
        server(5, p -> seek(p, net.minecraft.world.level.block.Blocks.END_PORTAL_FRAME, 92, 92, true));
        shot(300, "d_end");
        server(5, HorizonSmoke5::cave);
        look(5, 0, 0);
        shot(300, "d_cave_a");
        look(2, 110, 10);
        shot(60, "d_cave_b");
        look(2, 225, -15);
        shot(60, "d_cave_c");
        // break something and watch the world close it
        command(5, "gamemode survival");
        server(10, p -> {
            var level = p.serverLevel();
            p.teleportTo(level, 3.5, 80, 34.5, 0, 45);
            for (int i = 0; i < 5; i++) {
                var at = new net.minecraft.core.BlockPos(1 + i, 79, 37);
                p.gameMode.destroyBlock(at);
                broke = at;
            }
        });
        server(20, p -> System.out.println("SHOT STATE broken=" + p.serverLevel().getBlockState(broke)));
        server(700, p -> System.out.println("SHOT STATE healed=" + p.serverLevel().getBlockState(broke)));
        gui(true);
        look(2, 0, 40);
        shot(40, "d_flesh");
        server(5, p -> {
            for (var metal : Deep.METALS) cmd(p, "give @s lasthorizon:" + metal + "_pickaxe");
            cmd(p, "give @s lasthorizon:bloodstone_katana");
            cmd(p, "give @s lasthorizon:bloodstone_war_axe");
            cmd(p, "give @s lasthorizon:astralith_sword");
            cmd(p, "give @s lasthorizon:nexium_sword");
            cmd(p, "give @s lasthorizon:astralith_ingot 16");
            cmd(p, "item replace entity @s armor.head with lasthorizon:astralith_helmet");
            cmd(p, "item replace entity @s armor.chest with lasthorizon:astralith_chestplate");
            cmd(p, "item replace entity @s armor.legs with lasthorizon:astralith_leggings");
            cmd(p, "item replace entity @s armor.feet with lasthorizon:astralith_boots");
        });
        command(10, "gamemode creative");
        then(20, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player)));
        then(30, () -> {
            Screenshot.grab(Minecraft.getInstance().gameDirectory, "d_gear.png", Minecraft.getInstance().getMainRenderTarget(), m -> {});
            Minecraft.getInstance().setScreen(null);
        });
        then(5, () -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        look(5, 180, 0);
        shot(40, "d_worn");
        then(5, () -> Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON));
        story();
    }

    private static void at(double x, double y, double z, float yaw, float pitch) {
        server(5, p -> p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch));
    }

    private static void story() {
        command(5, "gamemode spectator");
        gui(false);
        // the city
        command(5, "horizon city");
        at(480, 150, -190, 180, 22);
        shot(500, "s_city_far");
        at(520, 112, -300, 140, 8);
        shot(200, "s_city_near");
        at(480.5, 83, -321, 180, -18);
        shot(100, "s_city_street");
        server(5, p -> System.out.println("SHOT CHEST " + p.serverLevel().getBlockEntity(new net.minecraft.core.BlockPos(487, 123, -452))));
        // weather
        at(.5, 100, 60.5, 180, -10);
        command(5, "horizon storm acid");
        gui(true);
        shot(100, "s_acid");
        command(5, "horizon storm lightning");
        shot(100, "s_lightning");
        command(5, "horizon storm shards");
        shot(100, "s_shards");
        command(5, "horizon storm mind");
        look(5, 180, -65);
        shot(120, "s_mind");
        command(5, "horizon storm calm");
        // an island comes down
        command(5, "gamemode creative");
        server(20, p -> {
            var level = p.serverLevel();
            for (int i = 1; i < 6; i++)
                for (int j = -3; j < 6; j++) {
                    var is = CorruptGen.island(i, j);
                    if (is == null || is.r() > 24 || Math.hypot(is.x(), is.z()) < 120) continue;
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(level, is.x() - 75, 130, is.z(), -90, 5);
                    Director.later(160, () -> System.out.println("SHOT ISLAND drop=" + FallingIsland.drop(level, p)));
                    return;
                }
        });
        gui(false);
        shot(200, "s_island_hang");
        shot(80, "s_island_shake");
        shot(75, "s_island_fall");
        shot(120, "s_island_crater");
        // the Walker, sleeping
        command(5, "gamemode spectator");
        server(10, p -> {
            var w = Titan.walker(p.serverLevel().getGameTime() + 100, 0, 0);
            var dir = new net.minecraft.world.phys.Vec3(w.x, 0, w.z).normalize();
            double x = w.x - dir.x * 500, z = w.z - dir.z * 500;
            p.teleportTo(p.serverLevel(), x, 140, z, (float) Math.toDegrees(Math.atan2(-dir.x, dir.z)), -8);
        });
        shot(200, "s_walker");
        // wake it with nine frames
        command(5, "gamemode survival");
        command(5, "difficulty peaceful");
        server(10, p -> {
            var level = p.serverLevel();
            p.teleportTo(level, 1.5, 81, 36.5, 180, 40);
            for (int x = 0; x < 3; x++)
                for (int z = 0; z < 3; z++) {
                    var at = new net.minecraft.core.BlockPos(x, 80, 29 + z);
                    level.setBlockAndUpdate(at.below(), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                    var f = new net.minecraft.world.entity.decoration.ItemFrame(level, at, net.minecraft.core.Direction.UP);
                    f.setItem(new net.minecraft.world.item.ItemStack(Story.PAGES.get(z * 3 + x).get()), false);
                    level.addFreshEntity(f);
                }
        });
        gui(true);
        server(60, p -> System.out.println("SHOT CHAPTER " + State.of(p.server).chapter));
        server(5, p -> {
            var w = Titan.walker(State.of(p.server).wakeAt, 0, 0);
            p.teleportTo(p.serverLevel(), 1.5, 82, 34.5, (float) Math.toDegrees(Math.atan2(-w.x, w.z)), -14);
        });
        shot(70, "s_wake");
        shot(70, "s_blast");
        shot(200, "s_leaving");
        // climbing
        command(5, "horizon titan climb");
        shot(120, "s_climb_start");
        command(5, "gamemode spectator");
        gui(false);
        at(150, 250, 190, 142, 0);
        shot(300, "s_titan_front");
        at(-120, 300, -150, -38, 8);
        shot(100, "s_titan_back");
        command(5, "gamemode creative");
        command(5, "horizon titan crown");
        command(2, "difficulty normal");
        gui(true);
        server(5, p -> { p.getAbilities().flying = false; p.onUpdateAbilities(); });
        command(2, "gamemode survival");
        server(2, p -> p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100000, 4)));
        look(5, 180, 8);
        shot(160, "s_waves");
        for (int i = 0; i < 5; i++)
            server(60, p -> {
                var mobs = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(80));
                System.out.println("SHOT WAVE mobs=" + mobs.size() + " chapter=" + State.of(p.server).chapter);
                mobs.forEach(m -> m.kill());
                if (p.getY() < 340) p.teleportTo(p.serverLevel(), .5, 344, 16.5, 180, 8);
            });
        shot(100, "s_grab");
        server(200, p -> System.out.println("SHOT INSIDE " + p.blockPosition().toShortString() + " chapter=" + State.of(p.server).chapter));
        command(2, "difficulty peaceful");
        look(5, 180, -6);
        shot(100, "s_inside");
        look(2, 130, -20);
        shot(40, "s_inside_b");
        command(2, "horizon pages");
        server(10, p -> {
            var at = new net.minecraft.core.BlockPos(Realms.TitanBody.INSIDE, Realms.TitanBody.FLOOR + 4, 0);
            var state = p.serverLevel().getBlockState(at);
            System.out.println("SHOT HEART " + state);
            state.useWithoutItem(p.serverLevel(), p, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
        });
        shot(100, "s_end_a");
        shot(120, "s_end_b");
        server(260, p -> System.out.println("SHOT HUSK " + p.level().dimension().location() + " " + p.blockPosition().toShortString()));
        command(2, "gamemode spectator");
        gui(false);
        at(-90, 170, 40, -32, 22);
        shot(200, "s_husk_wide");
        at(14.5, 122, 308, 24, 8);
        shot(100, "s_statue");
        command(2, "gamemode survival");
        gui(true);
        at(.5, 108, 318.5, 0, -10);
        shot(150, "s_rise_a");
        shot(100, "s_rise_b");
        server(450, p -> System.out.println("SHOT SKY " + p.level().dimension().location() + " " + p.blockPosition().toShortString() + " alive=" + p.isAlive()));
        look(5, 40, 15);
        shot(100, "s_sky_ground");
        command(2, "gamemode spectator");
        gui(false);
        at(-60, 240, -60, -45, 25);
        shot(100, "s_sky_wide");
        command(2, "gamemode creative");
        server(10, p -> cmd(p, "execute in minecraft:overworld run tp @s 0 100 0"));
        server(120, p -> System.out.println("SHOT RETURN " + p.level().dimension().location()));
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
