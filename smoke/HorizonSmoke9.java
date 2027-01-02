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
var mc = net.minecraft.client.Minecraft.getInstance(); command(20, "gamemode creative"); command(2, "difficulty normal"); command(2, "gamerule sendCommandFeedback false"); command(4, "locate structure minecraft:village_plains"); then(60, () -> {}); command(4, "town plains"); then(260, () -> {}); shot(4,"s1"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t1"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town desert"); then(260, () -> {}); shot(4,"s2"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t2"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town savanna"); then(260, () -> {}); shot(4,"s3"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t3"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town snow"); then(260, () -> {}); shot(4,"s4"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t4"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town taiga"); then(260, () -> {}); shot(4,"s5"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t5"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town swamp"); then(260, () -> {}); shot(4,"s6"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t6"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); command(4, "town jungle"); then(260, () -> {}); shot(4,"s7"); server(1, com.james.realm.SpaceTest::mid); command(2, "gamemode survival"); then(100, () -> {}); shot(2,"t7"); server(1, com.james.realm.SpaceTest::chat); then(20, () -> {}); server(1, com.james.realm.SpaceTest.talk(1)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(5)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, com.james.realm.SpaceTest.talk(9)); then(25, () -> {}); then(1, () -> { mc.setScreen(null); }); server(1, p -> System.out.println("SHOT TRIAL mem " + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1000000)); command(2, "time add 5000"); then(40, () -> {}); command(2, "gamemode creative"); server(4, com.james.realm.SpaceTest.over("Earth", 2200, .3, .9)); then(10, () -> { aim = true; yaw = com.james.realm.SpaceTest.yaw + 180; pitch = -com.james.realm.SpaceTest.pitch; }); then(4, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); mc.player.setSprinting(true); }); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 0")); server(1, com.james.realm.SpaceTest::map); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 1")); server(1, com.james.realm.SpaceTest::map); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 2")); server(1, com.james.realm.SpaceTest::map); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 3")); server(1, com.james.realm.SpaceTest::map); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 4")); server(1, com.james.realm.SpaceTest::map); then(20, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); server(1, com.james.realm.SpaceTest.tell("boost 5")); server(1, com.james.realm.SpaceTest::map); command(4, "gamemode survival");     }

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
