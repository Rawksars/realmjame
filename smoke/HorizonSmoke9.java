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
        var mc = net.minecraft.client.Minecraft.getInstance(); var o = mc.options;
        command(20, "gamemode creative"); command(2, "gamerule doMobSpawning false"); command(2, "gamerule sendCommandFeedback false"); command(2, "time set 3000"); command(2, "gamerule doDaylightCycle false"); command(2, "weather clear"); command(2, "tp @s ~ 120 ~"); command(4, "fill ~-14 119 ~-14 ~14 119 ~14 minecraft:grass_block"); command(2, "fill ~-14 119 ~15 ~14 119 ~40 minecraft:grass_block");
        look(2, 30, 6); then(1, () -> { o.hideGui = true; o.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT); }); shot(20, "a0");
        then(1, () -> o.keyUp.setDown(true)); shot(12, "a1"); shot(3, "a2"); then(1, () -> o.keySprint.setDown(true)); shot(16, "a3"); shot(3, "a4"); then(1, () -> o.keyJump.setDown(true)); shot(4, "a5"); then(1, () -> o.keyJump.setDown(false)); shot(4, "a6"); shot(3, "a7"); then(1, () -> { o.keyUp.setDown(false); o.keySprint.setDown(false); }); command(4, "tp @s ~ 127 ~"); shot(12, "a8"); shot(8, "a9"); shot(3, "b0"); then(6, () -> o.keyShift.setDown(true)); shot(10, "b1"); then(1, () -> o.keyShift.setDown(false));
        command(2, "item replace entity @s weapon.mainhand with minecraft:diamond_sword"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "aw1"); shot(2, "aw2"); shot(12, "aw3"); then(1, com.james.realm.StarTest::swing); shot(3, "ax1"); then(12, com.james.realm.StarTest::swing); shot(3, "ax2"); shot(3, "ax3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:dragonjaw_greatsword"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "bw1"); shot(2, "bw2"); shot(12, "bw3"); then(1, com.james.realm.StarTest::swing); shot(3, "bx1"); then(12, com.james.realm.StarTest::swing); shot(3, "bx2"); shot(3, "bx3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:shadowstep_knives"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "cw1"); shot(2, "cw2"); shot(12, "cw3"); then(1, com.james.realm.StarTest::swing); shot(3, "cx1"); then(12, com.james.realm.StarTest::swing); shot(3, "cx2"); shot(3, "cx3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:cherrywind_katana"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "dw1"); shot(2, "dw2"); shot(12, "dw3"); then(1, com.james.realm.StarTest::swing); shot(3, "dx1"); then(12, com.james.realm.StarTest::swing); shot(3, "dx2"); shot(3, "dx3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:frostpike"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "ew1"); shot(2, "ew2"); shot(12, "ew3"); then(1, com.james.realm.StarTest::swing); shot(3, "ex1"); then(12, com.james.realm.StarTest::swing); shot(3, "ex2"); shot(3, "ex3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:soulreaper"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "fw1"); shot(2, "fw2"); shot(12, "fw3"); then(1, com.james.realm.StarTest::swing); shot(3, "fx1"); then(12, com.james.realm.StarTest::swing); shot(3, "fx2"); shot(3, "fx3");
        command(2, "item replace entity @s weapon.mainhand with jamesrealm:stargrabbers"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "gw1"); shot(2, "gw2"); shot(12, "gw3"); then(1, com.james.realm.StarTest::swing); shot(3, "gx1"); then(12, com.james.realm.StarTest::swing); shot(3, "gx2"); shot(3, "gx3");
        command(2, "item replace entity @s weapon.mainhand with minecraft:diamond_pickaxe"); command(1, "tp @s ~ 120 ~"); look(4, 30, 4); then(6, com.james.realm.StarTest::swing); shot(2, "hw1"); shot(2, "hw2"); shot(12, "hw3"); then(1, com.james.realm.StarTest::swing); shot(3, "hx1"); then(12, com.james.realm.StarTest::swing); shot(3, "hx2"); shot(3, "hx3");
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
