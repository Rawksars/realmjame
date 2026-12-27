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

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        command(2, "weather clear 1000000");
        tp(2, 0.5, 182, -4.5);
        command(300, "fill -14 180 -14 14 180 16 smooth_stone");
        gui(false);
        // the old man, whole and then face to face
        command(2, "summon lasthorizon:shadow_man 0.5 181 2 {NoAI:1b,Rotation:[180f,0f]}");
        look(2, 0, -8);
        tp(2, 0.5, 181, -4.0);
        shot(60, "a_oldman");
        tp(2, 0.5, 183.4, -0.4);
        look(2, 0, 2);
        shot(60, "a_oldman_face");
        tp(2, -3.5, 182, -1.0);
        look(2, -55, 0);
        shot(60, "a_oldman_side");
        command(2, "kill @e[type=lasthorizon:shadow_man]");
        server(2, p -> p.serverLevel().getEntities().getAll().forEach(e -> { if (e instanceof ShadowMan) e.discard(); }));

        // winged raiders
        tp(2, 0.5, 182, -4.5);
        command(2, "effect give @s resistance 1000 4 true");
        command(2, "gamemode survival");
        server(2, p -> {
            for (int i = 0; i < 4; i++) {
                Raider r = Content.RAIDER.get().spawn(p.serverLevel(), new net.minecraft.core.BlockPos(i * 4 - 6, 181, 12),
                        net.minecraft.world.entity.MobSpawnType.EVENT);
                r.giveWings();
            }
        });
        look(2, 0, -20);
        gui(true);
        for (int i = 0; i < 4; i++) {
            then(35, () -> {
                Minecraft mc = Minecraft.getInstance();
                for (var e : mc.level.entitiesForRendering()) if (e instanceof Raider r) {
                    var d = r.position().add(0, .8, 0).subtract(mc.player.getEyePosition());
                    yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                    pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
                    break;
                }
            });
            shot(3, "b_wings" + i);
        }
        server(2, p -> {
            for (var e : p.serverLevel().getEntities().getAll()) if (e instanceof Raider r)
                System.out.println("SHOT raider " + r.position() + " flying=" + r.isFallFlying() + " hp=" + p.getHealth());
        });
        command(2, "kill @e[type=lasthorizon:raider]");
        command(2, "gamemode creative");

        // the sky as it closes, and the arrival
        tp(2, 0.5, 182, 0.5);
        command(2, "horizon start 100");
        command(2, "horizon goto 35");
        look(2, 0, -18);
        gui(false);
        then(1, () -> aim = false);
        then(340, () -> {});
        then(1, () -> aim = true);
        server(1, p -> { State s = State.of(p.server); look0(s); });
        shot(20, "c_sky35");
        command(2, "horizon goto 56");
        then(1, () -> aim = false);
        then(900, () -> {});
        then(1, () -> aim = true);
        shot(20, "c_sky56");
        command(2, "horizon goto 61");
        then(1, () -> aim = false);
        shot(40, "d_arrive1");
        shot(55, "d_arrive2");
        shot(14, "d_arrive3");
        shot(40, "d_arrive4");
        shot(50, "d_arrive5");
        then(60, () -> aim = true);
        look(1, 0, -50);
        shot(40, "d_land");
        command(2, "horizon goto 82");
        look(2, 0, -35);
        shot(200, "e_close82");
        command(2, "horizon goto 95");
        look(2, 0, -15);
        then(1, () -> aim = false);
        then(330, () -> {});
        then(1, () -> aim = true);
        shot(100, "e_grind95");
        shot(100, "e_grind95b");
        look(1, 180, -15);
        shot(60, "e_grind95c");
        report(2, "grind");
        command(2, "horizon stop");

        // the Shadow Man
        tp(20, 0.5, 182, 0.5);
        gui(true);
        command(200, "shadow summon");
        then(1, () -> aim = false);
        int[] at = {30, 75, 110, 135, 175, 230, 330, 450, 560, 615};
        int last = 0;
        for (int i = 0; i < at.length; i++) {
            shot(at[i] - last, "f_intro" + i);
            last = at[i];
        }
        report(120, "arena");
        then(1, () -> aim = true);
        command(2, "execute in lasthorizon:shadow_realm run data merge entity @e[type=lasthorizon:shadow_man,limit=1] {Health:200f}");
        for (int i = 0; i < 16; i++) {
            then(40, () -> {
                Minecraft mc = Minecraft.getInstance();
                for (var e : mc.level.entitiesForRendering()) if (e instanceof ShadowMan m) {
                    var d = m.position().add(0, 1, 0).subtract(mc.player.getEyePosition());
                    yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
                    pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) + 8;
                }
            });
            shot(2, "g_fight" + (i < 10 ? "0" : "") + i);
        }
        command(2, "shadow stop");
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
        if (mc.screen != null && !(mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen)) return;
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
