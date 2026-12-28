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
public class HorizonSmoke8 {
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

    private static void note(java.util.function.Supplier<String> s) { then(2, () -> System.out.println("TRIAL " + s.get())); }

    private static ServerPlayer me() { return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0); }

    private static net.minecraft.core.BlockPos at(int x, int y, int z) { return new net.minecraft.core.BlockPos(x, y, z); }

    private static String bars(int z) { return "gate@" + z + " shut=" + me().serverLevel().getBlockState(at(0, 61, z)).is(net.minecraft.world.level.block.Blocks.IRON_BARS); }

    private static void click(int x, int y, int z) {
        then(8, () -> me().gameMode.useItemOn(me(), me().serverLevel(), me().getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(x + .5, y + .5, z + .5), net.minecraft.core.Direction.NORTH, at(x, y, z), false)));
    }

    private static java.util.List<com.james.horizon.Warden2> bosses() {
        return me().serverLevel().getEntitiesOfClass(com.james.horizon.Warden2.class, me().getBoundingBox().inflate(70));
    }

    private static void act(int which, double aimX, double aimZ) {
        then(2, () -> {
            try {
                var b = bosses().get(0);
                for (String n : new String[]{"AIMX", "AIMZ"}) {
                    var f = com.james.horizon.Warden2.class.getDeclaredField(n);
                    f.setAccessible(true);
                    @SuppressWarnings("unchecked") var key = (net.minecraft.network.syncher.EntityDataAccessor<Float>) f.get(null);
                    b.getEntityData().set(key, (float) (n.equals("AIMX") ? aimX : aimZ));
                }
                var m = com.james.horizon.Warden2.class.getDeclaredMethod("begin", int.class);
                m.setAccessible(true);
                m.invoke(b, which);
            } catch (Exception x) { System.out.println("SHOT TRIAL act " + x); }
        });
    }

    private static void fly(String name, double x, double y, double z, int yaw, int pitch, int wait) {
        then(2, () -> { me().getAbilities().flying = true; me().onUpdateAbilities(); });
        tp(2, x, y, z);
        look(2, yaw, pitch);
        shot(wait, name);
    }

    private static void note(java.util.function.Supplier<String> s) { then(2, () -> System.out.println("SHOT TRIAL " + s.get())); }

    private static ServerPlayer me() { return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0); }

    private static void build() {
        command(2, "gamemode creative");
        command(2, "weather clear");
        command(2, "effect clear");
        command(2, "horizon volcano hall");
        then(200, () -> {});
        command(2, "gamemode survival");
        command(2, "effect give @s minecraft:resistance 600 4");
        command(2, "effect give @s minecraft:regeneration 600 4");
        note(() -> "v " + bars(37) + " " + bars(64) + " " + bars(89));
        tp(2, .5, 61, 17.5); then(10, () -> {});
        for (int[] t : new int[][]{{-5, 20}, {0, 25}, {5, 25}}) { tp(2, t[0] + .5, 61, t[1] + .5); then(15, () -> {}); }
        note(() -> "fires solved: " + bars(37));
        tp(2, .5, 61, 42.5); then(10, () -> {});
        click(0, 61, 42);
        then(5, () -> {});
        note(() -> "hint block " + me().serverLevel().getBlockState(at(-3, 60, 45)));
        then(60, () -> {});
        tp(2, -5.5, 61, 45.5); then(30, () -> {});
        note(() -> "fake stone " + me().serverLevel().getBlockState(at(-6, 60, 45)) + " player " + me().blockPosition() + " hp " + me().getHealth());
        tp(2, .5, 61, 60.5); then(10, () -> {});
        note(() -> "crossed: " + bars(64));
        tp(2, .5, 61, 75.5);
        for (int w = 0; w < 4; w++) {
            then(45, () -> {});
            then(2, () -> {
                var list = me().serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, me().getBoundingBox().inflate(30), m -> m.getTags().contains("lh_guard"));
                System.out.println("SHOT TRIAL guards " + list.size());
                list.forEach(m -> m.discard());
            });
        }
        then(45, () -> {});
        note(() -> "guard done: " + bars(89));
        command(2, "gamemode creative");
        command(2, "horizon volcano boss");
        fly("w0_start", .5, 68, 112.5, 0, 0, 20);
        then(5, () -> {});
        then(2, () -> me().serverLevel().getServer().execute(() -> {}));
        tp(2, .5, 61, 115.5); then(20, () -> {});
        note(() -> "bosses (creative) " + bosses().size());
        command(2, "gamemode survival"); tp(2, .5, 61, 116.5); then(10, () -> {});
        command(2, "gamemode creative");
        fly("w1_idle", .5, 70, 108.5, 0, 5, 40);
        act(1, .5, 116.5);
        fly("w2_slam", 14.5, 66, 112.5, 60, 8, 50);
        command(2, "horizon desert hall");
        then(200, () -> {});
        note(() -> "d " + bars(37) + " " + bars(64) + " " + bars(89));
        command(2, "gamemode survival");
        command(2, "effect give @s minecraft:resistance 600 4");
        tp(2, .5, 61, 28.5); then(10, () -> {});
        for (int i = 0; i < 4; i++) {
            int x = -6 + i * 4, turns = ((new int[]{2, 0, 3, 1})[i] - i + 4) % 4;
            for (int k = 0; k < turns; k++) click(x, 62, 31);
        }
        then(10, () -> {});
        note(() -> "pillars solved: " + bars(37));
        for (int[] s : new int[][]{{-9, 42}, {9, 45}, {-9, 53}, {9, 60}, {0, 56}}) { tp(2, s[0] + .5, 61, s[1] - .5); click(s[0], 61, s[1]); }
        then(10, () -> {});
        note(() -> "lamps: " + bars(64));
        command(2, "gamemode creative");
        command(2, "horizon desert boss");
        then(20, () -> {});
        command(2, "gamemode survival"); tp(2, .5, 61, 116.5); then(10, () -> {});
        command(2, "gamemode creative");
        fly("s1_idle", 13.5, 68, 120.5, 50, 22, 40);
        act(5, .5, 130.5 - 12);
        fly("s2_stab", 18.5, 66, 128.5, 90, 14, 20);
        command(2, "gamemode survival"); command(2, "effect give @s minecraft:resistance 600 4");
        tp(2, .5, 61, 144.5); then(5, () -> {});
        then(2, () -> bosses().get(0).setPos(.5, 61, 139.5));
        then(10, () -> {});
        note(() -> "mirror: act=" + bosses().get(0).getEntityData() + " plate " + me().serverLevel().getBlockState(at(0, 60, 144)));
        command(2, "gamemode creative");
        fly("s3_stun", 14.5, 68, 134.5, 60, 20, 15);
        tp(2, .5, 90, -39.5); then(5, () -> {});
        then(2, () -> me().getAbilities().flying = false);
        command(2, "gamemode survival");
        then(40, () -> {});
        then(2, () -> Minecraft.getInstance().options.keyShift.setDown(true));
        then(40, () -> {});
        then(2, () -> Minecraft.getInstance().options.keyShift.setDown(false));
        note(() -> "home: " + me().level().dimension().location().getPath());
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
