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
    private static boolean aim = true, grounded;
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

    private static void look(int delay, float y, float x) { then(delay, () -> { aim = true; yaw = y; pitch = x; }); }
    private static void tp(int delay, double x, double y, double z) { command(delay, "tp @s " + x + " " + y + " " + z); }
    private static void see(int delay, CameraType type) { then(delay, () -> Minecraft.getInstance().options.setCameraType(type)); }
    private static void ground(int delay, boolean on) { then(delay, () -> { grounded = on; var p = Minecraft.getInstance().player; if (on) p.getAbilities().flying = false; }); }

    private static void note(int delay, String label) {
        server(delay, p -> {
            var level = p.serverLevel();
            var box = p.getBoundingBox().inflate(60);
            var boss = level.getEntitiesOfClass(RotTree.class, box);
            System.out.println("SHOT STATE " + label + " dim=" + p.level().dimension().location().getPath() + " at=" + p.blockPosition().toShortString()
                    + " hp=" + p.getHealth() + "/" + p.getMaxHealth() + " folk=" + level.getEntitiesOfClass(ForeaFolk.class, box).size()
                    + " wild=" + level.getEntitiesOfClass(Wild.class, box).size() + " parts=" + level.getEntitiesOfClass(RotPart.class, box).size()
                    + (boss.isEmpty() ? "" : " boss=" + (int) boss.get(0).getHealth() + " phase=" + boss.get(0).phase() + " act=" + boss.get(0).act() + " bossAt=" + boss.get(0).blockPosition().toShortString())
                    + " fps=" + Minecraft.getInstance().getFps()
                    + " inv=" + p.getInventory().items.stream().filter(q -> !q.isEmpty()).map(q -> q.getCount() + "x" + q.getItem()).toList());
        });
    }

    private static boolean gate(ServerPlayer p, int z) {
        return p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(ForeaGen.DX, ForeaGen.DF + 2, z)).is(ForeaBlocks.GATE.get());
    }

    private static void click(ServerPlayer p, net.minecraft.core.BlockPos at) {
        var s = p.serverLevel().getBlockState(at);
        s.useWithoutItem(p.serverLevel(), p, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false));
    }

    private static List<Integer> tune() {
        try {
            var f = ForeaPuzzles.class.getDeclaredField("tune");
            f.setAccessible(true);
            return new ArrayList<>((List<Integer>) f.get(null));
        } catch (Exception x) { System.out.println("SHOT FAIL " + x); return List.of(); }
    }

    /** step the pads as the echo gave them */
    private static void answer() {
        then(5, () -> {
            var order = tune();
            System.out.println("SHOT NOTE tune " + order);
            var add = new ArrayList<Step>();
            int before = steps.size();
            for (int colour : order) {
                tp(8, ForeaGen.DX + .5, ForeaGen.DF + 1, ForeaGen.ROOM3 + 2.5);
                tp(8, ForeaGen.DX + ForeaGen.PADS[colour][0] + .5, ForeaGen.DF + 1, ForeaGen.ROOM3 + ForeaGen.PADS[colour][1] + .5);
            }
            tp(8, ForeaGen.DX + .5, ForeaGen.DF + 1, ForeaGen.ROOM3 + 2.5);
            while (steps.size() > before) add.add(steps.remove(before));
            java.util.Collections.reverse(add);
            steps.addAll(index, add);
        });
    }

    private static void mob(int delay, java.util.function.Supplier<? extends net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob>> type, double x, double y, double z, boolean frozen) {
        server(delay, p -> {
            var m = type.get().create(p.serverLevel());
            m.moveTo(x, y, z, 180, 0);
            m.yBodyRot = m.yHeadRot = 180;
            m.setNoAi(frozen);
            p.serverLevel().addFreshEntity(m);
        });
    }

    private static void hit(int delay, int index) {
        server(delay, p -> {
            for (var part : p.serverLevel().getEntitiesOfClass(RotPart.class, p.getBoundingBox().inflate(60)))
                if (part.index == index) { part.hurt(p.damageSources().playerAttack(p), 1000); System.out.println("SHOT NOTE hit " + index); }
        });
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "time set 6000");
        command(2, "horizon auto off");
        command(5, "gamemode creative");
        command(20, "horizon skylaria");
        then(150, () -> {});
        tp(2, SkylariaMap.X + .5, SkylariaMap.Y + 40, SkylariaMap.Z + .5);
        look(2, 141, 12);
        shot(60, "b0_far");
        tp(2, Forea.BX + .5, 215, Forea.BZ + 110);
        look(2, 180, 22);
        shot(80, "b1_near");
        // no glider: thrown back
        command(2, "clear @s");
        command(2, "gamemode survival");
        ground(1, true);
        tp(2, Forea.BX + .5, 122, Forea.BZ + .5);
        note(30, "noglider");
        // with one
        command(60, "tp @s " + Forea.BX + " 150 " + Forea.BZ);
        command(1, "give @s lasthorizon:paraglider");
        look(1, 0, 40);
        shot(30, "d0_dive");
        shot(40, "d1_dive");
        note(50, "arrived");
        look(1, 0, 25);
        shot(10, "d2_arrive");
        shot(80, "d3_glide");
        note(300, "landed");
        // the tour
        ground(1, false);
        command(2, "gamemode creative");
        command(2, "horizon forea");
        then(100, () -> {});
        tp(2, .5, 135, -70);
        look(2, 0, 25);
        shot(160, "f0_over");
        tp(2, -90, 122, 60);
        look(2, -125, 15);
        shot(120, "f1_grove");
        tp(2, 14.5, 95, .5);
        look(2, -66, 5);
        shot(80, "f2_forest");
        tp(2, ForeaGen.RX - 16, 99, ForeaGen.RZ - 16);
        look(2, -45, 18);
        shot(80, "v0_raccoon");
        tp(2, ForeaGen.RX + 2.5, 94, ForeaGen.RZ - 8);
        look(2, 0, 10);
        shot(40, "v1_raccoon");
        note(1, "village");
        server(2, p -> SkylariaLife.open(p, 9));
        shot(20, "v2_shop");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        tp(2, ForeaGen.SX + 16, 101, ForeaGen.SZ + 18);
        look(2, 138, 16);
        shot(100, "v3_shroom");
        tp(2, ForeaGen.SX + 2.5, 94, ForeaGen.SZ + 11);
        look(2, 180, 8);
        shot(40, "v4_shroom");
        // the beasts
        command(2, "horizon forea");
        tp(40, .5, 93, -9.5);
        look(2, 0, 8);
        mob(10, Forea.THORNLING, -6, 93, -2, true);
        mob(1, Forea.SNAPJAW, -3, 93, -1.5, true);
        mob(1, Forea.SPOREPOD, 0, 94.5, -2, true);
        mob(1, Forea.STUMPER, 3, 93, -1.5, true);
        mob(1, Forea.BAT, 6.5, 94, -2.5, true);
        shot(30, "m0_lineup");
        command(5, "kill @e[type=!player,distance=..30]");
        command(5, "gamemode survival");
        ground(1, true);
        tp(20, 60.5, 100, -60.5);
        then(60, () -> {});
        server(2, p -> {
            var at = p.position();
            for (var t : List.of(Forea.THORNLING.get(), Forea.SNAPJAW.get(), Forea.STUMPER.get(), Forea.BAT.get(), Forea.SPOREPOD.get())) {
                var m = t.create(p.serverLevel());
                m.moveTo(at.x + 4, at.y + (t == Forea.BAT.get() ? 4 : .5), at.z + 4, 0, 0);
                p.serverLevel().addFreshEntity(m);
            }
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 1200, 3));
        });
        look(2, -45, 10);
        shot(40, "m1_fight");
        note(160, "fought");
        command(2, "kill @e[type=!player,distance=..60]");
        note(20, "drops");
        command(2, "gamemode creative");
        ground(1, false);
        // the hollow
        command(2, "horizon forea dungeon");
        then(120, () -> {});
        tp(2, ForeaGen.DX + .5, 108, ForeaGen.DZ - 34);
        look(2, 0, -6);
        shot(100, "h0_tree");
        tp(2, ForeaGen.DX + .5, 103, ForeaGen.DZ - 3.5);
        look(2, 0, 50);
        shot(40, "h1_stair");
        tp(2, ForeaGen.DX + .5, ForeaGen.DF + 2, ForeaGen.ROOM1 - 7);
        look(2, 0, 8);
        shot(40, "p0_blooms");
        server(2, p -> {
            click(p, ForeaGen.BLOOMS[0]);
            System.out.println("SHOT STATE wrong lit=" + p.serverLevel().getBlockState(ForeaGen.BLOOMS[0]).getValue(ForeaBlocks.LIT));
            for (int colour : ForeaGen.ORDER) click(p, ForeaGen.BLOOMS[colour]);
            System.out.println("SHOT STATE blooms gate1shut=" + gate(p, ForeaGen.GATE1));
        });
        shot(20, "p1_blooms");
        tp(2, ForeaGen.DX - 1.5, ForeaGen.DF + 4, ForeaGen.ROOM2 - 9);
        look(2, 0, 32);
        shot(40, "p2_light");
        server(2, p -> {
            int[][] at = {{-4, 0}, {-4, -6}, {3, -6}, {3, 5}};
            for (int[] q : at) click(p, new net.minecraft.core.BlockPos(ForeaGen.DX + q[0], ForeaGen.DF + 2, ForeaGen.ROOM2 + q[1]));
            System.out.println("SHOT STATE light sink=" + p.serverLevel().getBlockState(ForeaGen.SINK).getValue(ForeaBlocks.LIT) + " gate2shut=" + gate(p, ForeaGen.GATE2));
        });
        shot(30, "p3_light");
        tp(2, ForeaGen.DX + .5, ForeaGen.DF + 4, ForeaGen.ROOM3 - 8);
        look(2, 0, 30);
        shot(40, "p4_echo");
        command(2, "gamemode survival");
        ground(1, true);
        tp(5, ForeaGen.DX + .5, ForeaGen.DF + 1, ForeaGen.ROOM3 + 2.5);
        server(10, p -> click(p, ForeaGen.ECHO));
        shot(18, "p5_echo");
        then(80, () -> {});
        answer();
        then(110, () -> {});
        answer();
        then(130, () -> {});
        answer();
        server(30, p -> System.out.println("SHOT STATE echo gate3shut=" + gate(p, ForeaGen.GATE3)));
        // the tree
        command(2, "gamemode creative");
        ground(1, false);
        command(2, "horizon forea boss");
        shot(40, "a0_ante");
        command(2, "gamemode survival");
        ground(1, true);
        server(2, p -> p.setInvulnerable(true));
        tp(2, ForeaGen.DX + .5, ForeaGen.DF + 1, ForeaGen.ARENA - 13);
        look(2, 0, -12);
        shot(30, "a1_intro");
        note(60, "boss");
        see(2, CameraType.FIRST_PERSON);
        shot(20, "a2_boss");
        for (int i = 0; i < 6; i++) shot(37, "a3_attack" + i);
        note(1, "fighting");
        // can a sac actually be aimed at
        server(2, p -> {
            for (var b : p.serverLevel().getEntitiesOfClass(RotTree.class, p.getBoundingBox().inflate(60))) b.setNoAi(true);
        });
        server(20, p -> {
            for (var part : p.serverLevel().getEntitiesOfClass(RotPart.class, p.getBoundingBox().inflate(60)))
                if (part.index == 0) {
                    p.teleportTo(p.serverLevel(), part.getX(), ForeaGen.DF + 1, part.getZ() - 3.2, 0, 10);
                    aim = true; yaw = 0; pitch = 8;
                }
        });
        then(20, () -> {
            var h = Minecraft.getInstance().hitResult;
            System.out.println("SHOT STATE aim " + (h instanceof net.minecraft.world.phys.EntityHitResult e ? e.getEntity().getType().toShortString() : h.getType().toString()));
        });
        shot(2, "a4_sac");
        server(2, p -> {
            for (var b : p.serverLevel().getEntitiesOfClass(RotTree.class, p.getBoundingBox().inflate(60))) b.setNoAi(false);
            p.setInvulnerable(false);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 6000, 3));
        });
        note(200, "hurting");
        server(2, p -> { p.setInvulnerable(true); p.removeAllEffects(); p.setHealth(p.getMaxHealth()); });
        tp(2, ForeaGen.DX + .5, ForeaGen.DF + 1, ForeaGen.ARENA - 12);
        look(2, 0, -5);
        for (int i = 0; i < 5; i++) hit(12, i);
        note(10, "burst");
        shot(20, "c0_break");
        look(1, 0, 20);
        shot(20, "c1_fall");
        shot(30, "c2_fall");
        note(70, "below");
        look(1, 0, -8);
        see(2, CameraType.FIRST_PERSON);
        for (int i = 0; i < 6; i++) shot(34, "e0_arm" + i);
        note(1, "arm");
        for (int i = 0; i < 8; i++) hit(14, 5);
        shot(30, "w0_dying");
        note(80, "won");
        shot(30, "w1_won");
        server(2, p -> System.out.println("SHOT STATE after lantern=" + p.serverLevel().getBlockState(ForeaGen.HEARTH).getValue(ForeaBlocks.LIT)
                + " chest=" + p.serverLevel().getBlockState(new net.minecraft.core.BlockPos(ForeaGen.DX + 3, ForeaGen.LOW + 1, ForeaGen.ARENA)).getBlock()
                + " door=" + gate(p, ForeaGen.DOOR)));
        shot(120, "w2_room");
        tp(2, ForeaGen.DX + .5, ForeaGen.LOW + 1, ForeaGen.ARENA + .5);
        key(10, true);
        note(60, "left");
        key(1, false);
    }

    private static void key(int delay, boolean down) { then(delay, () -> Minecraft.getInstance().options.keyShift.setDown(down)); }

    @SubscribeEvent
    public static void deaths(net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) System.out.println("SHOT DEATH " + e.getSource().getMsgId() + " at " + p.blockPosition().toShortString());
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
        if (mc.player.getAbilities().mayfly && !grounded) { mc.player.getAbilities().flying = true; }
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
