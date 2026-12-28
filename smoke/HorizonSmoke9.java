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
        command(2, "gamemode creative");
        command(2, "time set day");
        command(2, "weather clear");
        command(2, "difficulty peaceful");
        command(2, "tp @s 0 201 0");
        then(2, () -> {
            var l = me().serverLevel();
            for (int i = -3; i <= 3; i++) for (int k = -3; k <= 3; k++) l.setBlockAndUpdate(new net.minecraft.core.BlockPos(i, 200, k), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
        });
        command(2, "tp @s 0 201 0");
        then(60, () -> {});
        then(2, () -> {
            var inv = me().getInventory();
            String[] ids = {"lasthorizon:heartwood_blade", "lasthorizon:caldera_fang", "lasthorizon:sunpiercer", "lasthorizon:astralith_sword", "lasthorizon:nexium_pickaxe",
                    "lasthorizon:shadow_reaver", "minecraft:iron_sword", "jamesrealm:spider_artifact", "minecraft:arrow"};
            for (int i = 0; i < 9; i++) inv.setItem(i, stack(ids[i]));
            String[] more = {"lasthorizon:bloodstone_katana", "lasthorizon:voidiron_chestplate", "lasthorizon:skysteel_sword", "jamesrealm:bat_talisman", "jamesrealm:perfect_ruby_gemstone"};
            for (int i = 0; i < more.length; i++) inv.setItem(9 + i, stack(more[i]));
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, stack("lasthorizon:astralith_helmet"));
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, stack("lasthorizon:astralith_chestplate"));
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, stack("lasthorizon:bloodstone_leggings"));
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, stack("lasthorizon:nexium_boots"));
            inv.selected = 0;
        });
        then(2, () -> Minecraft.getInstance().setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(Minecraft.getInstance().player)));
        shot(20, "g1_inventory");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        look(2, 0, 5);
        shot(20, "g2_armour");
        then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        String[][] slots = {{"head", "helmet"}, {"chest", "chestplate"}, {"legs", "leggings"}, {"feet", "boots"}};
        then(2, () -> Minecraft.getInstance().options.hideGui = true);
        for (String set : new String[]{"astralith", "voidiron", "bloodstone", "nexium"}) {
            server(3, sp -> {
                var eq = net.minecraft.world.entity.EquipmentSlot.class;
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, stack("lasthorizon:" + set + "_helmet"));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, stack("lasthorizon:" + set + "_chestplate"));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, stack("lasthorizon:" + set + "_leggings"));
                sp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, stack("lasthorizon:" + set + "_boots"));
                sp.inventoryMenu.broadcastChanges();
                System.out.println("SHOT TRIAL wearing " + sp.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
            });
            then(20, () -> {
                var c = Minecraft.getInstance().player;
                System.out.println("SHOT TRIAL client had " + c.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
                c.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, stack("lasthorizon:" + set + "_helmet"));
                c.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, stack("lasthorizon:" + set + "_chestplate"));
                c.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, stack("lasthorizon:" + set + "_leggings"));
                c.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, stack("lasthorizon:" + set + "_boots"));
            });
            then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
            look(2, 0, 5);
            shot(30, "h_" + set + "_front");
            then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
            shot(20, "h_" + set + "_back");
        }
        then(2, () -> Minecraft.getInstance().options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        for (String which : new String[]{"caldera_fang", "sunpiercer"}) {
            server(5, sp -> {
                var l = sp.serverLevel();
                sp.teleportTo(0.5, 201, -2.5);
                sp.setYRot(0); sp.setXRot(3);
                for (var old : l.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(20))) old.discard();
                l.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                var h = net.minecraft.world.entity.EntityType.HUSK.create(l);
                h.moveTo(0.5, 201, 2.5, 180, 0);
                h.setNoAi(true);
                h.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
                h.setHealth(100);
                l.addFreshEntity(h);
            });
            server(20, sp -> {
                var bow = stack("lasthorizon:" + which);
                sp.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bow);
                sp.getInventory().setItem(8, stack("minecraft:arrow"));
                if (which.equals("caldera_fang")) bow.getItem().use(sp.level(), sp, net.minecraft.world.InteractionHand.MAIN_HAND);
                else {
                    bow.getItem().releaseUsing(bow, sp.level(), sp, bow.getUseDuration(sp) - 25);
                    for (var ar : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(20)))
                        System.out.println("SHOT TRIAL arrow " + ar.position() + " v " + ar.getDeltaMovement() + " sun " + ar.getPersistentData().getBoolean("lh_sun") + " held " + sp.getMainHandItem() + " game " + sp.gameMode.getGameModeForPlayer());
                }
            });
            server(30, sp -> {
                for (var h : sp.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(20)))
                    System.out.println("SHOT TRIAL " + which + " husk hp " + h.getHealth() + "/" + h.getMaxHealth() + " at " + h.position() + " glow " + h.hasGlowingTag() + h.getActiveEffects());
            });
        }
    }

    private static int n;
    private static int me0() { return n++; }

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
