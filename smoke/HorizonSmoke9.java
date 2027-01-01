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
var mc = net.minecraft.client.Minecraft.getInstance(); command(20, "gamemode creative"); command(2, "gamerule doMobSpawning false"); command(2, "gamerule doDaylightCycle false"); command(2, "gamerule sendCommandFeedback false"); command(2, "weather clear"); server(2, p -> { p.getAbilities().flying = true; p.onUpdateAbilities(); p.teleportTo(p.getX(), 200, p.getZ()); }); command(4, "time set 14500"); then(12, () -> { com.james.realm.SpaceTest.Eyes.to("Moon"); aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(40,"f1"); command(4, "time set 18000"); then(12, () -> { com.james.realm.SpaceTest.Eyes.to("Moon"); aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(40,"f2"); command(4, "time set 66000"); then(12, () -> { com.james.realm.SpaceTest.Eyes.to("Moon"); aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(40,"f3"); command(4, "time set 55000"); then(12, () -> { com.james.realm.SpaceTest.Eyes.to("Moon"); aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(40,"f4"); command(4, "time set 79000"); then(12, () -> { com.james.realm.SpaceTest.Eyes.to("Moon"); aim = true; yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(40,"f5"); command(4, "time set 4000"); then(2, () -> aim = true); server(4, com.james.realm.SpaceTest.over("Earth", 1200, 0.3, 1.1)); then(8, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(200,"f6"); then(2, () -> { aim = false; mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f7"); server(0, com.james.realm.SpaceTest.tell("07")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f8"); server(0, com.james.realm.SpaceTest.tell("08")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f9"); server(0, com.james.realm.SpaceTest.tell("09")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f10"); server(0, com.james.realm.SpaceTest.tell("10")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f11"); server(0, com.james.realm.SpaceTest.tell("11")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f12"); server(0, com.james.realm.SpaceTest.tell("12")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(25,"f13"); server(0, com.james.realm.SpaceTest.tell("13")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(60,"f14"); server(0, com.james.realm.SpaceTest.tell("14")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); then(1, () -> { mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false); }); command(4, "time set 4000"); then(2, () -> aim = true); server(4, com.james.realm.SpaceTest.over("Volthar", 1700, 1.0, 0.3)); then(8, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(200,"f15"); then(2, () -> { aim = false; mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f16"); server(0, com.james.realm.SpaceTest.tell("16")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f17"); server(0, com.james.realm.SpaceTest.tell("17")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f18"); server(0, com.james.realm.SpaceTest.tell("18")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f19"); server(0, com.james.realm.SpaceTest.tell("19")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f20"); server(0, com.james.realm.SpaceTest.tell("20")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f21"); server(0, com.james.realm.SpaceTest.tell("21")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(25,"f22"); server(0, com.james.realm.SpaceTest.tell("22")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(60,"f23"); server(0, com.james.realm.SpaceTest.tell("23")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); then(1, () -> { mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false); }); command(4, "time set 4000"); then(2, () -> aim = true); server(4, com.james.realm.SpaceTest.over("Aurelis", 1700, 1.0, 0.9)); then(8, () -> { yaw = com.james.realm.SpaceTest.yaw; pitch = com.james.realm.SpaceTest.pitch; }); shot(200,"f24"); then(2, () -> { aim = false; mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f25"); server(0, com.james.realm.SpaceTest.tell("25")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f26"); server(0, com.james.realm.SpaceTest.tell("26")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f27"); server(0, com.james.realm.SpaceTest.tell("27")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f28"); server(0, com.james.realm.SpaceTest.tell("28")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f29"); server(0, com.james.realm.SpaceTest.tell("29")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(true); }); shot(25,"f30"); server(0, com.james.realm.SpaceTest.tell("30")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(25,"f31"); server(0, com.james.realm.SpaceTest.tell("31")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); shot(60,"f32"); server(0, com.james.realm.SpaceTest.tell("32")); then(0, () -> { mc.options.keyUp.setDown(true); mc.options.keySprint.setDown(false); }); then(1, () -> { mc.options.keyUp.setDown(false); mc.options.keySprint.setDown(false); });     }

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
