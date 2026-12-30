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
        var mc = net.minecraft.client.Minecraft.getInstance();
        command(20, "gamemode creative"); command(2, "gamerule doMobSpawning false"); command(2, "gamerule sendCommandFeedback false"); command(2, "gamerule doFireTick false"); command(2, "time set 13400"); command(2, "gamerule doDaylightCycle false"); command(2, "weather clear"); command(2, "tp @s ~ 180 ~"); command(2, "fill ~-24 179 ~-30 ~24 179 ~12 minecraft:smooth_stone"); then(5, () -> { mc.gui.getChat().clearMessages(true); mc.options.renderDistance().set(6); mc.options.hideGui = true; });
        server(1, p -> { com.james.realm.StarTest.home = p.position(); });
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("gravemoss_sword")); server(8, com.james.realm.StarTest.art("gravemoss_sword")); shot(16, "gravemoss_sword"); then(44, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("prismatic_edge")); server(8, com.james.realm.StarTest.art("prismatic_edge")); shot(5, "prismatic_edge"); then(55, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("storm_rod")); server(8, com.james.realm.StarTest.art("storm_rod")); shot(5, "storm_rod"); then(55, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("gravity_maul")); server(8, com.james.realm.StarTest.art("gravity_maul")); shot(40, "gravity_maul"); then(20, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("leviathan_fork")); server(8, com.james.realm.StarTest.art("leviathan_fork")); shot(22, "leviathan_fork"); then(38, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("lumberjacks_pride")); server(8, com.james.realm.StarTest.art("lumberjacks_pride")); shot(5, "lumberjacks_pride"); then(55, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("titans_rib")); server(8, com.james.realm.StarTest.art("titans_rib")); shot(23, "titans_rib"); then(37, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("cherrywind_katana")); server(8, com.james.realm.StarTest.art("cherrywind_katana")); shot(5, "cherrywind_katana"); then(55, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("frostpike")); server(8, com.james.realm.StarTest.art("frostpike")); shot(14, "frostpike"); then(46, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, p -> com.james.realm.Armory.later(2, () -> {}));
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("rustbite_cutlass")); server(2, com.james.realm.StarTest.bash("rustbite_cutlass")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("willow_saber")); server(2, com.james.realm.StarTest.bash("willow_saber")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("candlewick_rapier")); server(2, com.james.realm.StarTest.bash("candlewick_rapier")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("moonlit_falchion")); server(2, com.james.realm.StarTest.bash("moonlit_falchion")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("honeycomb_blade")); server(2, com.james.realm.StarTest.bash("honeycomb_blade")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("clockwork_saber")); server(2, com.james.realm.StarTest.bash("clockwork_saber")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("gravemoss_sword")); server(2, com.james.realm.StarTest.bash("gravemoss_sword")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("prismatic_edge")); server(2, com.james.realm.StarTest.bash("prismatic_edge")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("anvilblade")); server(2, com.james.realm.StarTest.bash("anvilblade")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("dragonjaw_greatsword")); server(2, com.james.realm.StarTest.bash("dragonjaw_greatsword")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("titans_rib")); server(2, com.james.realm.StarTest.bash("titans_rib")); then(110, () -> {});
        server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest.arm("starfall_colossus")); server(2, com.james.realm.StarTest.bash("starfall_colossus")); then(110, () -> {});
        command(1, "kill @e[type=husk]"); server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12); server(1, com.james.realm.StarTest::tree); server(20, com.james.realm.StarTest::rocks); server(40, com.james.realm.StarTest.art("echo_pickaxe")); look(1, -90, 20); shot(26, "echo"); command(1, "tp @s ~-9 ~ ~"); server(1, p -> p.teleportTo(p.serverLevel(), com.james.realm.StarTest.home.x, com.james.realm.StarTest.home.y, com.james.realm.StarTest.home.z, 180, 12)); look(1, 180, 12);
        then(1, () -> mc.options.hideGui = false); server(2, com.james.realm.StarTest::smith); server(10, com.james.realm.StarTest.vdo("trade")); shot(30, "trade"); then(1, () -> mc.setScreen(null)); server(1, p -> { int i = 9; for (String s : new String[]{"dawnbreak", "celestial_chestplate", "ember_wand", "golden_harvest"}) p.getInventory().setItem(i++, com.james.realm.Armory.stack(s)); }); then(4, () -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player))); shot(20, "bag");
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
