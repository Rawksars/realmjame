package com.james.realm;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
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
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = JamesRealm.ID, value = Dist.CLIENT)
public class InvSmoke {
    private static boolean started;
    private static int t, wait;
    private static float yaw = 0, pitch = 5;

    private static void cmd(String c) { Minecraft.getInstance().player.connection.sendCommand(c); }
    private static void send(String s) { PacketDistributor.sendToServer(new Net.Text(s)); }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
        System.out.println("SHOT " + name + " screen=" + (mc.screen == null ? "none" : mc.screen.getTitle().getString()));
    }

    private static int find(String id) {
        var inv = Minecraft.getInstance().player.getInventory();
        for (int i = 0; i < 36; i++)
            if (!inv.getItem(i).isEmpty() && inv.getItem(i).getItem().toString().endsWith(id)) return i;
        return -1;
    }

    private static void report(String tag) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            ItemStack w = p.getMainHandItem();
            System.out.println("SHOT report " + tag + " gold=" + Economy.gold(p) + " slots=" + Trinkets.slots(p)
                    + " bag=" + Trinkets.bag(p).size() + " levels=" + p.experienceLevel + " str=" + Gear.total(p, Stat.STRENGTH)
                    + " speed=" + Gear.total(p, Stat.SPEED) + " weapon=" + w.getEnchantments() + " own=" + Enchants.lines(w).size());
        });
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.SURVIVAL, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            }
            return;
        }
        if (mc.player == null) return;
        t++;
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yBodyRot = yaw;
        mc.player.yHeadRot = yaw;
        var server = mc.getSingleplayerServer();
        if (t == 20) {
            cmd("gamerule doMobSpawning false");
            cmd("time set 6000");
            cmd("xp add @s 200 levels");
            cmd("jr gold 100000");
            cmd("effect give @s night_vision 600 0 true");
            cmd("effect give @s resistance 600 4 true");
            cmd("give @s diamond_sword");
            cmd("give @s jamesrealm:perfect_jasper_gemstone 2");
            cmd("give @s jamesrealm:rough_ruby_gemstone 12");
            cmd("item replace entity @s weapon.offhand with iron_sword");
        }
        if (t == 60) server.execute(() -> {
            var p = p(server);
            var level = p.serverLevel();
            int cx = p.chunkPosition().x, cz = p.chunkPosition().z;
            int spawners = 0, chests = 0, crystals = 0, mithril = 0, lanterns = 0;
            for (int x = cx - 6; x <= cx + 6; x++)
                for (int z = cz - 6; z <= cz + 6; z++) {
                    var chunk = level.getChunk(x, z);
                    var at = new net.minecraft.core.BlockPos.MutableBlockPos();
                    for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) for (int y = -59; y < 60; y++) {
                        var st = chunk.getBlockState(at.set(x * 16 + dx, y, z * 16 + dz));
                        if (st.getBlock() instanceof Mines.TreasureChest) { chests++; chest = at.immutable(); }
                        else if (st.is(net.minecraft.world.level.block.Blocks.SPAWNER)) {
                            var be = level.getBlockEntity(at.immutable());
                            if (be != null && be.saveWithoutMetadata(level.registryAccess()).toString().contains("jr_mine")) { spawners++; mines.add(at.immutable()); }
                        } else if (Gems.CRYSTALS.values().stream().anyMatch(c -> st.is(c.get()))) crystals++;
                        else if (st.is(Mines.MITHRIL_ORE.get())) mithril++;
                        else if (st.is(net.minecraft.world.level.block.Blocks.LANTERN)) lanterns++;
                    }
                }
            System.out.println("SHOT world spawners=" + spawners + " chests=" + chests + " crystals=" + crystals + " mithril=" + mithril + " lanterns=" + lanterns);
            for (var m : mines) System.out.println("SHOT mine at " + m.toShortString());
            var key = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jamesrealm", "flawed_ruby");
            System.out.println("SHOT recipe " + server.getRecipeManager().byKey(key).isPresent());
        });
        if (t == 100) server.execute(() -> {
            var p = p(server);
            var v = EntityType.VILLAGER.spawn(p.serverLevel(), p.blockPosition().offset(3, 0, 0), MobSpawnType.EVENT);
            var v2 = EntityType.VILLAGER.spawn(p.serverLevel(), p.blockPosition().offset(3, 0, 1), MobSpawnType.EVENT);
        });
        if (t == 220) server.execute(() -> {
            var p = p(server);
            var smiths = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, p.getBoundingBox().inflate(16),
                    v -> v.getVillagerData().getProfession() == Blacksmith.SMITH.get());
            System.out.println("SHOT smiths=" + smiths.size());
            if (!smiths.isEmpty()) { var v = smiths.get(0); v.setNoAi(true); p.interactOn(v, net.minecraft.world.InteractionHand.MAIN_HAND); Blacksmith.open(p); }
        });
        if (t == 260) send("smith:punch:" + find("diamond_sword"));
        if (t == 270) send("smith:punch:" + find("diamond_sword"));
        if (t == 300 && mc.screen != null) { var sc = mc.screen; int i = find("diamond_sword");
            sc.mouseClicked(sc.width / 2 - 100 + 19 + i * 18 + 8, Math.max(2, sc.height / 2 - 118) + 210 + 8, 0); }
        if (t == 320) { shot("a_smith"); mc.setScreen(null); }
        if (t == 330) server.execute(() -> {
            var p = p(server);
            var sword = p.getInventory().getItem(0);
            var menu = new net.minecraft.world.inventory.AnvilMenu(99, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(p.serverLevel(), p.blockPosition()));
            menu.getSlot(0).set(sword.copy());
            var gem = p.getInventory().getItem(findServer(p, "perfect_jasper_gemstone")).copy();
            menu.getSlot(1).set(gem);
            menu.createResult();
            var out = menu.getSlot(2).getItem();
            System.out.println("SHOT anvil gems=" + Gems.gems(out) + " str " + Gear.item(sword, Stat.STRENGTH) + " -> " + Gear.item(out, Stat.STRENGTH));
            if (!out.isEmpty()) p.getInventory().setItem(0, out.copy());
        });
        if (t == 350) mc.player.getInventory().selected = 0;
        if (t == 370) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 380) { var sc = mc.screen; shot("b_inventory"); mc.setScreen(null); }
        if (t == 430) server.execute(() -> {
            var p = p(server);
            Data.of(p).putDouble("CRIT_CHANCE", 0);
            var sword = new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD);
            Forge.bonus(sword);
            p.getInventory().setItem(0, sword.copy());
        });
        if (t == 480 || t == 500) {
            final boolean off = t == 500;
            server.execute(() -> {
                var p = p(server);
                var sword = p.getInventory().getItem(0).copy();
                if (off) p.getInventory().offhand.set(0, sword);
                var mob = EntityType.IRON_GOLEM.spawn(p.serverLevel(), p.blockPosition().offset(0, 0, 2), MobSpawnType.EVENT);
                mob.setNoAi(true);
                float before = mob.getHealth();
                if (off) Dual.strike(p, mob.getId()); else p.attack(mob);
                System.out.println("SHOT hit " + (off ? "offhand " : "mainhand ") + (before - mob.getHealth()) + " sword=" + sword.getComponents().get(net.minecraft.core.component.DataComponents.CUSTOM_DATA)
                        + " str=" + Gear.total(p, Stat.STRENGTH) + " mainAfter=" + p.getMainHandItem() + " offAfter=" + p.getOffhandItem());
                mob.discard();
            });
        }
        if (t == 520 && !mines.isEmpty()) {
            var m = mines.get(0);
            cmd("tp @s " + (m.getX() - 6) + " " + (m.getY() + 1) + " " + (m.getZ() + 5) + " -90 12");
            yaw = -90; pitch = 12;
        }
        if (t == 640) { mc.options.hideGui = true; mc.options.fov().set(90); }
        if (t == 660) shot("c_mine");
        if (t == 665) yaw = -135;
        if (t == 700) { shot("d_mine_side"); }
        if (t == 710) server.execute(() -> {
            var p = p(server);
            for (var m : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(20)))
                System.out.println("SHOT miner " + m.getName().getString() + " head=" + m.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
        });
        if (t == 720 && chest != null) {
            cmd("tp @s " + (chest.getX() - 2) + " " + (chest.getY() + 1) + " " + chest.getZ() + " -90 30");
            yaw = -90; pitch = 30;
        }
        if (t == 800) shot("e_chest");
        if (t == 810 && mines.size() > 1) {
            var m = mines.get(mines.size() - 1);
            cmd("tp @s " + (m.getX() + 7) + " " + (m.getY() + 1) + " " + (m.getZ() + 4) + " 90 8");
            yaw = 90; pitch = 8;
        }
        if (t == 920) shot("f_mine_other");
        if (t == 930) { mc.options.hideGui = false; mc.options.fov().set(70); server.execute(() -> {
            var p = p(server);
            var level = p.serverLevel();
            var at = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int x = -520; x < -300 && cave == null; x++) for (int z = -160; z < 40 && cave == null; z++) for (int y = 0; y < 40; y++) {
                if (!level.getBlockState(at.set(x, y, z)).is(net.minecraft.world.level.block.Blocks.LANTERN)) continue;
                if (mines.stream().anyMatch(m -> m.distSqr(at) < 625)) continue;
                int open = 0;
                for (int i = 1; i <= 8; i++) if (level.getBlockState(at.offset(i, 1, 0)).isAir()) open++; else break;
                if (open >= 7) { cave = at.immutable(); break; }
            }
            System.out.println("SHOT cave " + cave);
        }); }
        if (t == 990 && cave != null) { cmd("tp @s " + cave.getX() + " " + (cave.getY() + 1) + " " + cave.getZ() + " -90 15"); yaw = -90; pitch = 15; }
        if (t == 1090) { mc.options.hideGui = true; }
        if (t == 1100) shot("g_cave");
        if (t == 1110) { mc.options.hideGui = false; yaw = 0; pitch = 5; cmd("tp @s 0 120 0"); cmd("fill -3 118 -3 6 118 6 stone"); cmd("tp @s 0 119 0"); }
        if (t == 1160) server.execute(() -> {
            var p = p(server);
            for (int i = 0; i < 2; i++) { var v = EntityType.VILLAGER.spawn(p.serverLevel(), p.blockPosition().offset(3, 0, i), MobSpawnType.EVENT); v.setNoAi(true); }
        });
        if (t == 1500) server.execute(() -> {
            var p = p(server);
            var smiths = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, p.getBoundingBox().inflate(16),
                    v -> v.getVillagerData().getProfession() == Blacksmith.SMITH.get());
            System.out.println("SHOT smiths=" + smiths.size() + " tick=" + p.tickCount);
            if (!smiths.isEmpty()) Blacksmith.open(p);
        });
        if (t == 1540) send("smith:punch:0");
        if (t == 1550) send("smith:punch:0");
        if (t == 1590 && mc.screen != null) mc.screen.mouseClicked(mc.screen.width / 2 - 100 + 19 + 8, Math.max(2, mc.screen.height / 2 - 118) + 210 + 8, 0);
        if (t == 1610) { shot("a_smith"); mc.setScreen(null); }
        if (t == 1620) server.execute(() -> {
            var p = p(server);
            var sword = p.getInventory().getItem(0);
            var menu = new net.minecraft.world.inventory.AnvilMenu(99, p.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(p.serverLevel(), p.blockPosition()));
            menu.getSlot(0).set(sword.copy());
            menu.getSlot(1).set(Gems.of(Gems.KINDS.get(6), 4, 1));
            menu.createResult();
            var out = menu.getSlot(2).getItem();
            System.out.println("SHOT anvil sockets=" + Gems.sockets(sword) + " gems=" + Gems.gems(out) + " str " + Gear.item(sword, Stat.STRENGTH) + " -> " + Gear.item(out, Stat.STRENGTH));
            if (!out.isEmpty()) p.getInventory().setItem(0, out.copy());
        });
        if (t == 1650) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 1670) { var i = mc.player.getInventory().getItem(0); for (var l : i.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level), mc.player, net.minecraft.world.item.TooltipFlag.NORMAL)) System.out.println("SHOT tip " + l.getString()); shot("b_inventory"); }
        if (t == 1690) mc.stop();
    }

    private static final java.util.List<net.minecraft.core.BlockPos> mines = new java.util.ArrayList<>();
    private static net.minecraft.core.BlockPos chest, cave;

    private static net.minecraft.server.level.ServerPlayer p(net.minecraft.client.server.IntegratedServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static int findServer(net.minecraft.server.level.ServerPlayer p, String id) {
        for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).getItem().toString().endsWith(id)) return i;
        return 0;
    }
}
