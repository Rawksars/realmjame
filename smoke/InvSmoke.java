package com.james.realm;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = JamesRealm.ID, value = Dist.CLIENT)
public class InvSmoke {
    private static boolean started;
    private static int wait, index, t;
    private static float yaw, pitch;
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
        p.getServer().getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(4).withSuppressedOutput(), c);
    }

    private static void shot(int delay, String name) {
        then(delay, () -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
            System.out.println("SHOT " + name);
        });
    }

    /** a lit stone room high in the air, with a row of creatures facing the camera */
    private static void lineup(int delay, String name, int from, int count) {
        server(delay, p -> {
            ServerLevel level = p.serverLevel();
            level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60)).forEach(Mob::discard);
            var ids = new ArrayList<>(Creatures.DEFS.keySet());
            for (int i = from; i < Math.min(ids.size(), from + count); i++) {
                int n = i - from;
                var type = Creatures.TYPES.get(ids.get(i)).get();
                Mob m = type.create(level);
                double x = (n % 6 - 2.5) * 2.4, z = 5 + (n / 6) * 3.0, y = 200 + (n / 6) * 1.2;
                m.moveTo(x + .5, y, z, 180, 0);
                m.setYHeadRot(180);
                m.yBodyRot = 180;
                m.setNoAi(true);
                m.setNoGravity(true);
                level.addFreshEntity(m);
            }
            System.out.println("SHOT spawned " + name + " " + ids.size());
        });
        then(5, () -> { yaw = 0; pitch = 10; });
        shot(30, name);
    }

    private static void build() {
        server(20, p -> {
            cmd(p, "gamerule doMobSpawning false");
            cmd(p, "gamerule doDaylightCycle false");
            cmd(p, "time set 6000");
            cmd(p, "effect give @s night_vision infinite 0 true");
            cmd(p, "fill -10 198 -4 10 198 18 smooth_stone");
            cmd(p, "tp @s 0.5 201 -2.5");
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        });
        then(5, () -> { Minecraft.getInstance().options.hideGui = true; Minecraft.getInstance().options.fov().set(80); });
        for (int i = 0, n = 1; i < Creatures.DEFS.size(); i += 12, n++) lineup(10, "a_creatures" + n, i, 12);

        // gear and gems in the inventory
        server(10, p -> {
            p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(60)).forEach(Mob::discard);
            p.getInventory().clearContent();
            int slot = 0;
            for (int i = 0; i < 6; i++) p.getInventory().setItem(slot++, Vault.make(0, i, 3, p.getRandom()));
            for (int i = 0; i < 3; i++) p.getInventory().setItem(slot++, Vault.make(1, i, 3, p.getRandom()));
            p.getInventory().setItem(slot++, Vault.make(1, 3, 4, p.getRandom()));
            for (int i = 0; i < 4; i++) p.getInventory().setItem(slot++, Vault.make(2, i, 2, p.getRandom()));
            for (int type = 3; type < 7; type++) p.getInventory().setItem(slot++, Vault.make(type, type - 3, 4, p.getRandom()));
            for (int i = 0; i < Gems.KINDS.size(); i++) p.getInventory().setItem(slot++, Gems.of(Gems.KINDS.get(i), i % 5, 1));
            p.getInventory().setItem(slot++, new ItemStack(Enrich.RECOMBOBULATOR.get()));
            p.getInventory().setItem(slot++, new ItemStack(Enrich.ITEMS.get("strength").get()));
            p.getInventory().setItem(slot, new ItemStack(Enrich.SWAPPER.get()));
            p.setGameMode(GameType.SURVIVAL);
        });
        then(10, () -> { var mc = Minecraft.getInstance(); mc.options.hideGui = false; mc.setScreen(new InventoryScreen(mc.player)); });
        shot(20, "b_inventory");
        then(2, () -> Minecraft.getInstance().setScreen(null));
        then(2, () -> Minecraft.getInstance().player.getInventory().selected = 0);
        shot(30, "c_held");

        // every armor set worn
        for (int set = 0; set < 5; set++) {
            int k = set;
            server(5, p -> {
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying = true;
                p.onUpdateAbilities();
                var slots = new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD,
                        net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
                for (int i = 0; i < 4; i++) p.setItemSlot(slots[i], Vault.make(3 + i, k, 3, p.getRandom()));
            });
            then(5, () -> { var o = Minecraft.getInstance().options; o.hideGui = true; o.setCameraType(CameraType.THIRD_PERSON_FRONT); o.fov().set(45); yaw = 0; pitch = 0; });
            shot(30, "d_armor" + k + "_front");
            then(1, () -> Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK));
            shot(10, "d_armor" + k + "_back");
        }
        then(2, () -> { var o = Minecraft.getInstance().options; o.setCameraType(CameraType.FIRST_PERSON); o.fov().set(100); });

        // the mines
        String[] kinds = {"lapis", "diamond", "goblin", "redstone", "gold", "obsidian", "gunpowder"};
        for (int i = 0; i < kinds.length; i++) {
            int n = i, layout = i % 4;
            int cx = 200 + i * 100;
            server(10, p -> { p.teleportTo(cx + .5, 80, .5); });
            server(60, p -> {
                ServerLevel level = p.serverLevel();
                cmd(p, "fill " + (cx - 2) + " 79 -2 " + (cx + 2) + " 79 2 glass");
                MineGen.build(level, p.getRandom(), new BlockPos(cx, -20, 0), kinds[n], layout);
                double y = layout == 2 ? -17 : -14;
                p.teleportTo(cx + (layout == 2 ? .5 : -13.5), y, layout == 2 ? -15.5 : .5);
            });
            then(5, () -> { yaw = layout == 2 ? 0 : -90; pitch = 12; });
            shot(120, "e_mine_" + kinds[i] + "_" + MineGen.LAYOUTS[i % 4]);
        }

        // the abyss
        server(10, p -> p.teleportTo(1500.5, 80, .5));
        server(40, p -> {
            ServerLevel level = p.serverLevel();
            for (int x = -12; x <= 12; x++)
                for (int y = -1; y <= 12; y++)
                    for (int z = -12; z <= 12; z++) {
                        BlockPos q = new BlockPos(1500 + x, -45 + y, z);
                        boolean air = y >= 0 && y < 11 && Math.abs(x) < 11 && Math.abs(z) < 11;
                        var wall = Caves.wall(Caves.Theme.ABYSS, q, p.getRandom());
                        level.setBlock(q, air ? Blocks.CAVE_AIR.defaultBlockState() : y < 0 ? Blocks.SCULK.defaultBlockState()
                                : wall != null ? wall : Blocks.DEEPSLATE.defaultBlockState(), 2);
                    }
            for (int x = -10; x <= 10; x++)
                for (int z = -10; z <= 10; z++) {
                    Caves.onFloor(level, new BlockPos(1500 + x, -45, z), Caves.Theme.ABYSS, p.getRandom());
                    Caves.onCeiling(level, new BlockPos(1500 + x, -35, z), Caves.Theme.ABYSS, p.getRandom());
                }
            for (int i = -6; i <= 6; i += 6) Caves.landmark(level, new BlockPos(1500 + i, -45, 5), Caves.Theme.ABYSS, p.getRandom());
            p.teleportTo(1500.5, -41, -10);
        });
        then(5, () -> { yaw = 0; pitch = 0; });
        shot(100, "f_abyss");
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
        if (mc.player == null || mc.level == null || !ready) return;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yBodyRot = yaw;
        mc.player.yHeadRot = yaw;
        if (mc.player.getAbilities().mayfly) mc.player.getAbilities().flying = true;
        if (index >= steps.size()) { mc.stop(); return; }
        if (++t >= steps.get(index).delay()) { t = 0; steps.get(index++).run().run(); }
    }
}
