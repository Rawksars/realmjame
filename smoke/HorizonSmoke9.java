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

@EventBusSubscriber(modid = "jcraft", value = Dist.CLIENT)
public class HorizonSmoke9 {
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

    private static void look(String name, int x, int y, int z, int yaw, int pitch) {
        tp(2, x + .5, y, z + .5);
        look(2, yaw, pitch);
        shot(70, name);
    }



    private static void note(java.util.function.Supplier<String> s) { then(2, () -> System.out.println("SHOT TRIAL " + s.get())); }

    private static ServerPlayer me() { return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0); }

    private static String bird() {
        var list = me().serverLevel().getEntitiesOfClass(com.james.horizon.Bird.class, me().getBoundingBox().inflate(60));
        return "dim=" + me().level().dimension().location().getPath() + " birds=" + list.size() + " riding=" + (me().getVehicle() instanceof com.james.horizon.Bird)
                + " near=" + (list.isEmpty() ? -1 : (int) list.get(0).distanceTo(me())) + " y=" + (int) me().getY() + " hp=" + me().getHealth()
                + " mods=" + net.neoforged.fml.ModList.get().isLoaded("jcraft");
    }

    private static net.minecraft.world.item.ItemStack stack(String id) {
        return new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id)));
    }

    private static void build() {
var mc = net.minecraft.client.Minecraft.getInstance(); command(20, "gamemode creative"); command(2, "difficulty normal"); command(2, "time set 2000"); command(2, "weather clear"); command(2, "gamerule doMobSpawning false"); command(2, "gamerule doDaylightCycle false"); command(2, "gamerule sendCommandFeedback false"); then(1, () -> mc.options.hideGui = false); command(2, "tp @s 0 201 0 0 12"); command(10, "fill -32 199 -6 15 200 40 grass_block"); command(2, "tp @s 0 201 0 0 12"); server(1, com.james.horizon.LevTest::seek); server(1, com.james.realm.SpellTest.set("05,tornado,90")); server(1, com.james.realm.SpellTest::town); command(1,"effect give @s night_vision infinite 0 true"); then(10, () -> {}); server(1, com.james.realm.SpellTest::cast); then(40, () -> {}); shot(1,"t1"); then(2500, () -> {}); server(1, com.james.realm.SpellTest::folk); command(1, "tp @s 0 201 3.4 0 8"); then(6, () -> { aim = true; yaw = 0; pitch = 8; }); then(10, () -> {}); shot(1,"v0"); server(1, com.james.realm.SpellTest.chat(7, null)); then(40, () -> {}); shot(1,"v1"); server(1, com.james.realm.SpellTest.chat(1, "shop")); then(40, () -> {}); shot(1,"v2"); server(1, com.james.realm.SpellTest.chat(5, "teach")); server(1, com.james.realm.SpellTest.chat(4, "forge")); then(30, () -> { mc.setScreen(null); mc.options.hideGui = true; }); server(2, com.james.horizon.LevTest.see(0, -26,16,-34,0,8,0)); then(150, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"c0"); server(2, com.james.horizon.LevTest.see(0, 0,3,-16,0,6,0)); then(50, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"c1"); server(2, com.james.horizon.LevTest.see(0, 0,-27,50,0,-26,90)); then(50, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"c2"); server(2, com.james.horizon.LevTest.see(0, 0,-29,80,0,-22,101)); then(50, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"c3"); server(2, com.james.horizon.LevTest.see(1, -44,24,-48,0,16,0)); then(150, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"q0"); server(2, com.james.horizon.LevTest.see(1, 0,2,-13,0,4,8)); then(50, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(2,"q1"); server(2, com.james.horizon.LevTest.see(0, 0,-32,68,0,-28,80)); then(40, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); command(1,"gamemode survival"); command(1,"effect give @s resistance infinite 4 true"); command(1,"effect give @s regeneration infinite 9 true"); server(1, com.james.horizon.LevTest.boss(0)); then(66, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(1, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k0"); then(40, () -> {}); server(1, com.james.horizon.LevTest.does(1)); then(16, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k1"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(2)); then(24, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k2"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(4)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k3"); then(50, () -> {}); server(1, com.james.horizon.LevTest::wound); then(30, () -> {}); server(1, com.james.horizon.LevTest.does(6)); then(20, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k5"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(5)); then(50, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"k6"); then(50, () -> {}); server(1, com.james.horizon.LevTest::say); server(1, com.james.horizon.LevTest::end); then(50, () -> {}); shot(1,"k9"); then(70, () -> {}); server(1, com.james.horizon.LevTest::say); command(1,"gamemode creative"); server(2, com.james.horizon.LevTest.see(1, 0,-2,-11,0,2,4)); then(40, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); command(1,"gamemode survival"); command(1,"effect give @s resistance infinite 4 true"); command(1,"effect give @s regeneration infinite 9 true"); server(1, com.james.horizon.LevTest.boss(1)); then(66, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(1, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b0"); then(40, () -> {}); server(1, com.james.horizon.LevTest.does(1)); then(8, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b1"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(2)); then(40, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b2"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(5)); then(24, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b3"); then(50, () -> {}); server(1, com.james.horizon.LevTest::wound); then(30, () -> {}); server(1, com.james.horizon.LevTest.does(6)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b5"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(3)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"b6"); then(50, () -> {}); server(1, com.james.horizon.LevTest::say); server(1, com.james.horizon.LevTest::end); then(50, () -> {}); shot(1,"b9"); then(70, () -> {}); server(1, com.james.horizon.LevTest::say); command(1,"gamemode creative"); command(1,"time set 15000"); command(1, "tp @s 0 201 0 0 0"); then(20, () -> {}); command(1,"gamemode survival"); command(1,"effect give @s resistance infinite 4 true"); command(1,"effect give @s regeneration infinite 9 true"); server(1, com.james.horizon.LevTest.boss(2)); then(66, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(1, () -> {}); then(6, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w0"); then(40, () -> {}); server(1, com.james.horizon.LevTest.does(1)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w1"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(2)); then(20, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w2"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(3)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w3"); then(50, () -> {}); server(1, com.james.horizon.LevTest.does(4)); then(50, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w4"); then(50, () -> {}); server(1, com.james.horizon.LevTest::wound); then(30, () -> {}); server(1, com.james.horizon.LevTest.does(6)); then(60, () -> {}); server(1, com.james.horizon.LevTest::gaze); then(5, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(1,"w6"); then(50, () -> {}); server(1, com.james.horizon.LevTest::say); server(1, com.james.horizon.LevTest::end); then(50, () -> {}); shot(1,"w9"); then(70, () -> {}); server(1, com.james.horizon.LevTest::say); command(1,"gamemode creative"); server(1, com.james.realm.SpaceTest::bag);     }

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
        if (mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen || mc.screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen
                || mc.screen instanceof net.minecraft.client.gui.screens.ProgressScreen || mc.screen instanceof net.minecraft.client.gui.screens.ConfirmScreen) return;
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
