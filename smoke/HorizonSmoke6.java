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
public class HorizonSmoke6 {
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
            var mc = Minecraft.getInstance();
            var s = State.of(p.server);
            var l = p.level().dimension() == Titan.SKY ? Whale.frame(p.serverLevel()).stood(p.position()) : Vec3.ZERO;
            System.out.println("SHOT STATE " + label + " dim=" + p.level().dimension().location().getPath() + " at=" + p.blockPosition().toShortString()
                    + " hp=" + p.getHealth() + "/" + p.getMaxHealth() + " phase=" + Whale.phase + " boss=" + (int) Whale.health + " act=" + Whale.act
                    + " riders=" + Whale.riders.size() + " on=" + WhaleClient.riding() + " local=" + (int) l.x + "," + (int) l.y + "," + (int) l.z
                    + " parts=" + p.serverLevel().getEntitiesOfClass(WhalePart.class, p.getBoundingBox().inflate(70)).size()
                    + " free=" + s.whaleFree + " xp=" + p.experienceLevel + " boons=" + p.getPersistentData().getCompound("lh_boons") + " fps=" + mc.getFps());
        });
    }

    private static void act(int delay, int which, double du, double dv) {
        server(delay, p -> {
            var l = Whale.frame(p.serverLevel()).stood(p.position());
            Whale.act = which;
            Whale.actAt = p.serverLevel().getGameTime();
            Whale.tu = (float) (l.x + du);
            Whale.tv = (float) (l.z + dv);
            Whale.send(p.serverLevel());
        });
    }

    /** look at an eye and loose a full draw */
    private static void shoot(int delay, int eye) {
        then(delay, () -> {
            var mc = Minecraft.getInstance();
            var f = Whale.frame(SkyView.time(0), SkyView.since(SkyView.time(0)), Whale.seen.fought());
            Vec3 d = f.world(Whale.EYES[eye]).subtract(mc.player.getEyePosition());
            double flat = Math.hypot(d.x, d.z);
            aim = true;
            yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            pitch = (float) -Math.toDegrees(Math.atan2(d.y + flat * flat * .0028, flat));
        });
        then(3, () -> Minecraft.getInstance().options.keyUse.setDown(true));
        then(30, () -> Minecraft.getInstance().options.keyUse.setDown(false));
    }

    private static void build() {
        command(2, "gamemode creative");
        command(2, "time set 6000");
        command(2, "horizon skylaria");
        then(120, () -> {});
        ground(1, true);
        command(2, "gamemode survival");
        command(2, "xp set @s 12 levels");
        tp(2, SkylariaMap.ALTAR_AT.getX() + .5, SkylariaMap.ALTAR_AT.getY() + .2, SkylariaMap.ALTAR_AT.getZ() + 7.5);
        look(2, 180, 5);
        shot(80, "g0_threads");
        tp(2, SkylariaMap.ALTAR_AT.getX() + .5, SkylariaMap.ALTAR_AT.getY() + .2, SkylariaMap.ALTAR_AT.getZ() + 2.0);
        shot(30, "g1_near");
        key(5, true);
        key(10, false);
        note(20, "blessed");
        // the lock
        server(5, p -> {
            var s = State.of(p.server);
            Vec3 eye = SkyWorld.cyclone(p.serverLevel().getGameTime(), s.skyAt);
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOW_FALLING, 200, 0));
            p.teleportTo(eye.x + SkyWorld.RIM - 60, 240, eye.z);
        });
        look(2, 90, 0);
        note(2, "before_zap");
        for (int i = 0; i < 4; i++) shot(9, "g2_zap" + i);
        note(20, "zapped");
        // the whale from outside, at peace
        ground(1, false);
        command(2, "gamemode creative");
        command(2, "clear @s");
        server(2, p -> {
            var s = State.of(p.server);
            var f = Whale.frame(p.serverLevel().getGameTime() + 150, s.skyAt, 0);
            Vec3 at = f.centre().add(f.right().scale(95)).add(f.ahead().scale(55)).add(0, 14, 0);
            Vec3 d = f.centre().add(0, -6, 0).subtract(at);
            p.teleportTo(at.x, at.y, at.z);
            float a = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            Minecraft.getInstance().execute(() -> { aim = true; yaw = a; pitch = 9; });
        });
        shot(150, "w0_outside");
        // on to it
        command(2, "gamemode survival");
        ground(1, true);
        command(2, "horizon whale");
        command(2, "effect give @s resistance 600 3");
        command(2, "effect give @s regeneration 600 3");
        command(2, "give @s bow[enchantments={levels:{power:5,infinity:1}}]");
        command(2, "give @s arrow 64");
        note(50, "boarded");
        look(1, 0, -8);
        shot(10, "w1_emerge");
        shot(35, "w2_emerge");
        note(90, "fight");
        server(1, p -> Whale.rest = 4000);
        look(1, 0, -18);
        shot(20, "w3_fight");
        note(2, "shoot0");
        shoot(2, 0);
        shoot(8, 1);
        shoot(8, 2);
        note(30, "shot");
        act(2, Whale.TENDRIL, 0, 4);
        look(2, 0, 12);
        shot(20, "a0_tendril");
        shot(30, "a1_stuck");
        note(2, "stuck");
        server(2, p -> {
            for (var q : p.serverLevel().getEntitiesOfClass(WhalePart.class, p.getBoundingBox().inflate(60)))
                if (q.index == 3) { q.hurt(p.damageSources().playerAttack(p), 9); System.out.println("SHOT NOTE cut"); }
        });
        note(5, "cut");
        then(100, () -> {});
        act(2, Whale.BLAST, 0, 6);
        look(2, 0, -5);
        shot(30, "a2_blast");
        shot(12, "a3_burst");
        then(30, () -> {});
        act(2, Whale.SWEEP, 0, 4);
        shot(38, "a4_sweep");
        then(50, () -> {});
        note(2, "swept");
        act(2, Whale.GRAB, 0, 0);
        shot(46, "a5_grab");
        shot(16, "a6_slam");
        note(50, "grabbed");
        then(70, () -> {});
        // over it goes
        server(2, p -> { Whale.fought = p.serverLevel().getGameTime() - Whale.OVER - 25; Whale.send(p.serverLevel()); });
        look(2, 0, -10);
        look(2, 40, -10);
        shot(30, "r0_rolling");
        shot(50, "r1_over");
        note(2, "inverted");
        shoot(2, 1);
        note(30, "shot_over");
        shot(2, "r2_over");
        see(2, CameraType.THIRD_PERSON_BACK);
        shot(10, "r3_behind");
        see(2, CameraType.FIRST_PERSON);
        then(120, () -> {});
        // the end of it
        server(2, p -> {
            Whale.health = 1;
            Whale.act = 0;
            Whale.rest = 4000;
            for (var q : p.serverLevel().getEntitiesOfClass(WhalePart.class, p.getBoundingBox().inflate(70)))
                if (q.index == 1) {
                    var arrow = new net.minecraft.world.entity.projectile.Arrow(p.serverLevel(), p, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
                    System.out.println("SHOT NOTE last " + q.hurt(p.damageSources().arrow(arrow, p), 9));
                }
        });
        then(3, () -> aim = false);
        note(30, "dead");
        for (int i = 0; i < 5; i++) shot(55, "f" + i);
        then(60, () -> {});
        note(2, "free");
        look(1, 0, -5);
        shot(20, "f5_after");
        key(2, true);
        then(2, () -> Minecraft.getInstance().options.keyJump.setDown(true));
        then(6, () -> Minecraft.getInstance().options.keyJump.setDown(false));
        key(1, false);
        note(20, "leapt");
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
