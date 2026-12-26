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
        command(2, "weather clear 1000000");

        // raiders up close, on a stage built once the chunks are there
        command(2, "tp @s 0.5 182 -4.5");
        command(300, "fill -12 180 -12 12 180 14 smooth_stone");
        for (int i = 0; i < 6; i++)
            command(3, "summon lasthorizon:raider " + (i * 1.5 - 3.3) + " 181 1 {NoAI:1b}");
        server(5, p -> {
            int n = 0;
            for (var e : p.serverLevel().getEntities().getAll()) if (e instanceof Raider r) {
                r.finalizeSpawn(p.serverLevel(), p.serverLevel().getCurrentDifficultyAt(r.blockPosition()),
                        net.minecraft.world.entity.MobSpawnType.EVENT, null);
                r.setYRot(180); r.yBodyRot = 180; r.yHeadRot = 180;
                n++;
            }
            System.out.println("SHOT raiders placed " + n);
        });
        look(2, 0, 8);
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        shot(100, "a_raiders");
        command(2, "kill @e[type=lasthorizon:raider]");
        command(2, "summon lasthorizon:horror -3 182.5 3 {NoAI:1b,Rotation:[180f,0f]}");
        command(2, "summon lasthorizon:shadow_man 2.5 181 4 {NoAI:1b,Rotation:[180f,0f]}");
        shot(60, "a_boss_models");
        command(2, "kill @e[type=lasthorizon:horror]");
        server(2, p -> p.serverLevel().getEntities().getAll().forEach(e -> { if (e instanceof ShadowMan) e.discard(); }));

        // raiders actually fighting
        command(2, "effect give @s resistance 1000 3 true");
        command(2, "gamemode survival");
        for (int i = 0; i < 3; i++) command(2, "summon lasthorizon:raider " + (i * 3 - 3) + " 181 10");
        report(2, "duel0");
        look(2, 0, 10);
        shot(40, "a_duel_1");
        shot(60, "a_duel_2");
        report(100, "duel1");
        command(2, "kill @e[type=lasthorizon:raider]");
        command(2, "gamemode creative");

        // their bomb
        command(2, "horizon start 100");
        command(2, "horizon goto 40");
        command(2, "horizon raid");
        report(200, "raid");
        server(2, p -> {
            var b = State.of(p.server).raidBomb;
            p.teleportTo(p.serverLevel(), b.getX() + .5, b.getY() + 7, b.getZ() - 14.5, 0, 22);
        });
        then(2, () -> Minecraft.getInstance().options.hideGui = false);
        look(2, 0, 22);
        shot(300, "c_their_bomb");
        server(2, p -> p.serverLevel().removeBlock(State.of(p.server).raidBomb, false));
        report(60, "defused");
        shot(2, "c_defused");
        command(2, "horizon stop");

        // one world down, the next moves in
        command(20, "horizon start 100 3");
        command(2, "horizon goto 62");
        report(200, "three");
        server(2, p -> { State s = State.of(p.server); s.armed = 30; s.setDirty(); });
        report(600, "next_planet");
        look(2, 0, -40);
        shot(100, "c_next_planet");
        command(2, "horizon stop");

        // the Shadow Man
        command(2, "tp @s 0.5 182 0.5");
        command(200, "shadow summon");
        then(1, () -> aim = false);
        shot(45, "f_intro_1");
        shot(105, "f_intro_2");
        shot(100, "f_intro_3");
        shot(100, "f_intro_4");
        shot(60, "f_intro_5");
        report(120, "arena");
        look(2, 180, -15);
        shot(100, "g_arena");
        command(2, "gamemode survival");
        command(2, "effect clear @s");
        report(120, "before_cast_out");
        command(2, "damage @s 1000 minecraft:generic");
        report(100, "cast_out");
        shot(2, "g_cast_out");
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
