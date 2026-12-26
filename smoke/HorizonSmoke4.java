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
public class HorizonSmoke4 {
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

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        server(2, p -> { p.getAbilities().flying = true; p.onUpdateAbilities(); });
        command(2, "tp @s ~ 110 ~");

        // raiders up close
        server(5, p -> {
            cmd(p, "fill -12 180 -12 12 180 14 smooth_stone");
            cmd(p, "tp @s 0.5 182 -4.5");
        });
        for (int i = 0; i < 6; i++)
            command(2, "summon lasthorizon:raider " + (i * 1.6 - 3.5) + " 181 2 {NoAI:1b,Tags:[\"show\"]}");
        server(5, p -> {
            for (var e : p.serverLevel().getEntities().getAll()) if (e instanceof Raider r) {
                r.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(r.blockPosition()),
                        net.minecraft.world.entity.MobSpawnType.EVENT, null);
                r.setYRot(180); r.yBodyRot = 180; r.yHeadRot = 180;
            }
        });
        look(2, 0, 8);
        shot(40, "a_raiders");
        command(2, "summon lasthorizon:horror 0.5 183 4 {NoAI:1b,Rotation:[180f,0f]}");
        command(2, "summon lasthorizon:shadow_man 5 181 6 {NoAI:1b,Rotation:[180f,0f]}");
        command(2, "kill @e[type=lasthorizon:raider]");
        shot(40, "a_boss_models");
        command(2, "kill @e[type=lasthorizon:horror]");
        server(2, p -> p.serverLevel().getEntities().getAll().forEach(e -> { if (e instanceof ShadowMan) e.discard(); }));
        command(2, "tp @s 0.5 110 0.5");

        // three worlds
        command(10, "horizon start 100 3");
        command(2, "horizon goto 62");
        command(2, "horizon pause");
        report(100, "three");
        look(100, 0, -40);
        shot(200, "b_planets_front");
        look(2, 125, -35);
        shot(30, "b_planets_left");
        look(2, -115, -48);
        shot(30, "b_planets_right");

        // their invasion
        command(2, "horizon resume");
        command(2, "horizon raid");
        report(120, "raid");
        server(2, p -> {
            State s = State.of(p.server);
            var b = s.raidBomb;
            p.teleportTo(p.serverLevel(), b.getX() + .5, b.getY() + 5, b.getZ() - 12.5, 0, 18);
        });
        look(2, 0, 18);
        shot(200, "c_their_bomb");
        look(2, 0, -5);
        shot(30, "c_their_bomb_up");
        server(2, p -> { State s = State.of(p.server); s.raidTicks = 40; });
        then(2, () -> Minecraft.getInstance().options.hideGui = false);
        shot(100, "d_lose_start");
        shot(150, "d_lose_space");
        shot(90, "d_lose_break");
        report(150, "lost");
        command(2, "horizon stop");
        command(2, "gamemode creative");
        server(2, p -> { p.getAbilities().flying = true; p.onUpdateAbilities(); });
        command(2, "tp @s 0.5 140 0.5");

        // a distant collision
        report(100, "stopped");
        command(2, "horizon distant nexus");
        server(2, p -> {});
        // the azimuth is random: face it
        then(2, () -> { aim = true; pitch = -22; yaw = -Beyond.azimuthNow(); });
        shot(600, "e_distant_approach");
        shot(330, "e_distant_hit");
        shot(200, "e_distant_ring");
        shot(500, "e_distant_nexus");

        // the Shadow Man
        command(2, "tp @s 0.5 110 0.5");
        command(2, "shadow summon");
        then(1, () -> aim = false);
        shot(60, "f_intro_1");
        shot(90, "f_intro_2");
        shot(100, "f_intro_3");
        shot(40, "f_intro_4");
        shot(80, "f_intro_5");
        shot(50, "f_intro_6");
        report(90, "arena");
        command(2, "effect give @s resistance infinite 4 true");
        command(2, "effect give @s night_vision infinite 0 true");
        command(2, "gamemode survival");
        look(2, 180, -18);
        for (int i = 0; i < 12; i++) shot(55, "g_fight_" + (char) ('a' + i));
        look(2, 180, 25);
        for (int i = 0; i < 6; i++) shot(55, "g_floor_" + (char) ('a' + i));
        then(2, () -> { var o = Minecraft.getInstance().options; o.setCameraType(CameraType.THIRD_PERSON_BACK); });
        look(2, 180, -5);
        shot(40, "g_third");
        then(2, () -> { var o = Minecraft.getInstance().options; o.setCameraType(CameraType.FIRST_PERSON); });
        report(2, "fighting");
        command(2, "shadow defeat");
        then(1, () -> aim = false);
        shot(60, "h_end_1");
        shot(100, "h_end_2");
        shot(100, "h_end_3");
        shot(70, "h_end_4");
        report(120, "after");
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
