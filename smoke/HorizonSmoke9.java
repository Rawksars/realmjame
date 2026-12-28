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
        command(2, "gamemode creative"); command(2, "time set day"); command(2, "difficulty normal");
        server(2, sp -> { sp.getAbilities().flying = true; sp.onUpdateAbilities(); });
        command(2, "tp @s 0 210 0"); then(40, () -> {});
        server(2, sp -> { for (int i = -9; i <= 9; i++) for (int k = -9; k <= 9; k++) sp.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(i, 200, k), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState()); });
        then(10, () -> {}); command(2, "tp @s 0.5 201 0.5"); then(20, () -> {});
        server(2, sp -> com.james.realm.UiTest.setup(sp));
        command(2, "gamemode survival"); command(2, "give @s minecraft:iron_sword"); command(2, "give @s minecraft:bread 12");
        look(2, 0, 0); shot(60, "u_hud");
        then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        for (String id : new String[]{"wolf", "blaze", "ender_dragon", "bee", "warden", "clockwork_owl", "elephant", "unicorn"}) { server(2, sp -> com.james.realm.UiTest.out(sp, id)); shot(40, "p_" + id); }
        then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        server(2, sp -> com.james.realm.UiTest.hits(sp));
        server(2, sp -> com.james.realm.UiTest.pets(sp)); shot(30, "u_pets");
        then(2, () -> { var w = Minecraft.getInstance().getWindow(); com.james.realm.UiTest.click(w.getGuiScaledWidth() / 2.0 - 100, w.getGuiScaledHeight() / 2.0 + 72); }); shot(20, "u_petbook");
        server(2, sp -> com.james.realm.UiTest.stats(sp)); shot(20, "u_stats");
        server(2, sp -> com.james.realm.UiTest.shop(sp)); shot(20, "u_shop");
        server(2, sp -> com.james.realm.UiTest.book(sp)); shot(20, "u_book");
        then(2, () -> com.james.realm.UiTest.guide(-1, 0)); shot(20, "g_next");
        then(2, () -> com.james.realm.UiTest.guide(2, 0)); shot(20, "g_fight");
        then(2, () -> com.james.realm.UiTest.guide(12, 4)); shot(20, "g_mach");
        then(2, () -> com.james.realm.UiTest.guide(20, 7)); shot(20, "g_sky");
        then(2, () -> com.james.realm.UiTest.guide(4, 12)); shot(20, "g_pet");
        then(2, () -> System.out.println("SHOT TRIAL entries " + com.james.realm.UiTest.entries()));
        then(2, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player))); shot(20, "u_inv");
        server(2, sp -> sp.openMenu(new net.minecraft.world.SimpleMenuProvider((i, inv, q) -> net.minecraft.world.inventory.ChestMenu.threeRows(i, inv), net.minecraft.network.chat.Component.literal("Chest")))); shot(20, "u_chest");
        server(2, sp -> sp.openMenu(new net.minecraft.world.SimpleMenuProvider((i, inv, q) -> new net.minecraft.world.inventory.AnvilMenu(i, inv), net.minecraft.network.chat.Component.literal("Repair & Name")))); shot(20, "u_anvil");
        then(2, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.PauseScreen(true))); shot(20, "u_pause");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        command(2, "gamemode creative");
        server(2, sp -> { sp.getAbilities().flying = true; sp.onUpdateAbilities(); });
        command(2, "tp @s 24 215 -40"); then(60, () -> {});
        server(2, sp -> FurnTest.room(sp)); then(40, () -> {});
        for (int row = 0; row < 8; row++) for (int half = 0; half < 2; half++) {
            int r = row, h = half;
            command(2, "gamemode spectator");
            command(2, "tp @s " + (12 + h * 24 - .5) + " 206 " + (r * 3 - 8)); look(4, 0, 30); shot(14, "f" + r + (h == 0 ? "a" : "b"));
        }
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
