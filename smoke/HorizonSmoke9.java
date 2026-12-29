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
        command(2, "gamemode creative"); command(2, "gamerule doMobSpawning false"); command(2, "gamerule fallDamage false"); command(2, "time set 14000"); command(2, "weather clear"); command(2, "gamerule sendCommandFeedback false");
        server(2, sp -> { sp.getAbilities().flying = true; sp.onUpdateAbilities(); });
        command(2, "tp @s 24 212 -12"); then(60, () -> {});
        server(2, sp -> com.james.realm.MagTest.rows(sp)); then(70, () -> {});
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        look(2, 0, 45); shot(10, "w_all");
        command(2, "tp @s 6 203.2 -5.5"); look(2, 0, 30); shot(12, "w00");
        command(2, "tp @s 24 203.2 -5.5"); look(2, 0, 30); shot(12, "w01");
        command(2, "tp @s 42 203.2 -5.5"); look(2, 0, 30); shot(12, "w02");
        command(2, "tp @s 6 203.2 1.5"); look(2, 0, 30); shot(12, "w10");
        command(2, "tp @s 24 203.2 1.5"); look(2, 0, 30); shot(12, "w11");
        command(2, "tp @s 42 203.2 1.5"); look(2, 0, 30); shot(12, "w12");
        command(2, "tp @s 6 203.2 8.5"); look(2, 0, 30); shot(12, "w20");
        command(2, "tp @s 24 203.2 8.5"); look(2, 0, 30); shot(12, "w21");
        command(2, "tp @s 42 203.2 8.5"); look(2, 0, 30); shot(12, "w22");
        command(2, "tp @s 6 203.2 15.5"); look(2, 0, 30); shot(12, "w30");
        command(2, "tp @s 24 203.2 15.5"); look(2, 0, 30); shot(12, "w31");
        command(2, "tp @s 42 203.2 15.5"); look(2, 0, 30); shot(12, "w32");
        command(2, "tp @s 6 203.2 22.5"); look(2, 0, 30); shot(12, "w40");
        command(2, "tp @s 24 203.2 22.5"); look(2, 0, 30); shot(12, "w41");
        command(2, "tp @s 42 203.2 22.5"); look(2, 0, 30); shot(12, "w42");
        command(2, "tp @s 0 206 196"); then(60, () -> {}); command(2, "gamemode survival");
        server(2, sp -> com.james.realm.MagTest.set(sp, "updraft_vane")); server(60, sp -> com.james.realm.MagTest.say(sp, "updraft_vane"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "swift_totem")); server(75, sp -> com.james.realm.MagTest.say(sp, "swift_totem"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "lodestar")); server(75, sp -> com.james.realm.MagTest.say(sp, "lodestar"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "ember_hearth")); server(75, sp -> com.james.realm.MagTest.say(sp, "ember_hearth"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "steam_vent")); server(75, sp -> com.james.realm.MagTest.say(sp, "steam_vent"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "cinder_trap")); server(75, sp -> com.james.realm.MagTest.say(sp, "cinder_trap"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "storm_spire")); server(75, sp -> com.james.realm.MagTest.say(sp, "storm_spire"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "mending_plinth")); server(75, sp -> com.james.realm.MagTest.say(sp, "mending_plinth"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "timber_heart")); server(260, sp -> com.james.realm.MagTest.say(sp, "timber_heart"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "pasture_totem")); server(230, sp -> com.james.realm.MagTest.say(sp, "pasture_totem"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "harvest_bell")); server(260, sp -> com.james.realm.MagTest.say(sp, "harvest_bell"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "saint_lamp")); server(75, sp -> com.james.realm.MagTest.say(sp, "saint_lamp"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "feast_idol")); server(75, sp -> com.james.realm.MagTest.say(sp, "feast_idol"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "second_breath")); server(75, sp -> com.james.realm.MagTest.say(sp, "second_breath"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "geyser_pad")); server(22, sp -> com.james.realm.MagTest.say(sp, "geyser_pad"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "bellows_crucible")); server(75, sp -> com.james.realm.MagTest.say(sp, "bellows_crucible"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "meteor_caller")); server(75, sp -> com.james.realm.MagTest.say(sp, "meteor_caller"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "blink_gate")); server(45, sp -> com.james.realm.MagTest.say(sp, "blink_gate"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "thunder_dash")); server(22, sp -> com.james.realm.MagTest.say(sp, "thunder_dash"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "storm_quarry")); server(75, sp -> com.james.realm.MagTest.say(sp, "storm_quarry"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "seed_sower")); server(75, sp -> com.james.realm.MagTest.say(sp, "seed_sower"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "feather_grove")); server(75, sp -> com.james.realm.MagTest.say(sp, "feather_grove"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "leaf_reaper")); server(75, sp -> com.james.realm.MagTest.say(sp, "leaf_reaper"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "soul_magnet")); server(75, sp -> com.james.realm.MagTest.say(sp, "soul_magnet"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "wind_mantle")); server(75, sp -> com.james.realm.MagTest.say(sp, "wind_mantle"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "spirit_shepherd")); server(140, sp -> com.james.realm.MagTest.say(sp, "spirit_shepherd"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "plasma_lance")); server(75, sp -> com.james.realm.MagTest.say(sp, "plasma_lance"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "arc_furnace")); server(75, sp -> com.james.realm.MagTest.say(sp, "arc_furnace"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "dynamo")); server(75, sp -> com.james.realm.MagTest.say(sp, "dynamo"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "hot_house")); server(75, sp -> com.james.realm.MagTest.say(sp, "hot_house"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "charcoal_kiln")); server(75, sp -> com.james.realm.MagTest.say(sp, "charcoal_kiln"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "harvest_oven")); server(75, sp -> com.james.realm.MagTest.say(sp, "harvest_oven"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "phoenix_brazier")); server(75, sp -> com.james.realm.MagTest.say(sp, "phoenix_brazier"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "hearth_spirit")); server(120, sp -> com.james.realm.MagTest.say(sp, "hearth_spirit"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "cleansing_fire")); server(75, sp -> com.james.realm.MagTest.say(sp, "cleansing_fire"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "crystal_nursery")); server(1260, sp -> com.james.realm.MagTest.say(sp, "crystal_nursery"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "ore_bloom")); server(340, sp -> com.james.realm.MagTest.say(sp, "ore_bloom"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "thorn_field")); server(75, sp -> com.james.realm.MagTest.say(sp, "thorn_field"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "stun_bell")); server(135, sp -> com.james.realm.MagTest.say(sp, "stun_bell"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "golem_waker")); server(75, sp -> com.james.realm.MagTest.say(sp, "golem_waker"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "sage_shrine")); server(75, sp -> com.james.realm.MagTest.say(sp, "sage_shrine"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "cradle_tree")); server(75, sp -> com.james.realm.MagTest.say(sp, "cradle_tree"));
        server(2, sp -> com.james.realm.MagTest.set(sp, "sanctuary")); server(75, sp -> com.james.realm.MagTest.say(sp, "sanctuary"));
        command(2, "gamemode creative"); server(2, sp -> com.james.realm.MagTest.set(sp, "ore_dowser")); command(2, "fill 3 196 197 -3 198 203 stone"); command(2, "setblock 2 198 203 diamond_ore"); command(2, "setblock 0 198 204 gold_ore"); command(2, "setblock 3 197 204 redstone_ore"); command(2, "setblock -2 197 203 emerald_ore"); command(2, "tp @s 0 202 197"); look(2, 0, 40); shot(50, "w_dowse");
        server(2, sp -> com.james.realm.MagTest.set(sp, "steam_vent")); command(2, "tp @s 0 204 190"); look(2, 0, 15); shot(100, "w_steam");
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
