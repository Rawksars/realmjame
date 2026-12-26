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
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.EASY, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
        if (t == 20) { cmd("gamerule doMobSpawning false"); cmd("time set 6000"); cmd("effect give @s night_vision 900 0 true"); mc.options.fov().set(85); }
        if (t > 30 && t < 1400) mc.player.getAbilities().flying = true;
        // the two show-piece mines, built into solid ground
        if (t == 40) { mc.options.hideGui = true; cmd("tp @s 200 -8 0"); yaw = -90; pitch = 0; }
        if (t == 90) cmd("jr lapisquarry");
        if (t == 100) { cmd("tp @s 207 -3 -6"); yaw = -67; pitch = 14; }
        if (t == 240) shot("a_lapis");
        if (t == 245) { cmd("tp @s 228 -5 -9"); yaw = 45; pitch = 6; }
        if (t == 320) shot("b_lapis_other");
        if (t == 330) { cmd("tp @s 320 -44 0"); yaw = -90; pitch = 0; }
        if (t == 380) cmd("jr diamondreserve");
        if (t == 390) { cmd("tp @s 327 -39 -6"); yaw = -67; pitch = 14; }
        if (t == 530) shot("c_diamond");
        if (t == 535) { cmd("tp @s 348 -41 -9"); yaw = 45; pitch = 6; }
        if (t == 610) shot("d_diamond_other");
        if (t == 615) server.execute(() -> {
            var p = p(server);
            for (var m : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(32)))
                System.out.println("SHOT miner " + m.getName().getString());
        });
        // ordinary caves, one per theme we can find
        if (t == 620) server.execute(() -> {
            var level = p(server).serverLevel();
            int[][] places = {{0, 0}, {1500, 1500}, {-2000, 700}, {3000, -2500}, {-3500, -3500}, {5000, 2000}};
            var at = new net.minecraft.core.BlockPos.MutableBlockPos();
            for (int[] c : places) {
                if (themes.size() >= 6) break;
                for (int cx = (c[0] >> 4) - 3; cx <= (c[0] >> 4) + 3; cx++)
                    for (int cz = (c[1] >> 4) - 3; cz <= (c[1] >> 4) + 3; cz++) {
                        level.getChunk(cx, cz);
                        for (int tries = 0; tries < 400; tries++) {
                            at.set(cx * 16 + tries % 16, -55 + (tries * 7) % 100, cz * 16 + (tries / 16) % 16);
                            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isSolid()) continue;
                            if (at.getY() > level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ()) - 12) continue;
                            int open = 0;
                            while (open < 9 && level.getBlockState(at.offset(open + 1, 1, 0)).isAir()) open++;
                            if (open < 8) continue;
                            var th = Caves.theme(level, at.getX(), at.getY(), at.getZ());
                            themes.putIfAbsent(th.title, at.immutable());
                        }
                    }
            }
            System.out.println("SHOT themes " + themes.keySet());
        });
        if (t >= 700 && t < 1300 && (t - 700) % 100 == 0) {
            int i = (t - 700) / 100;
            var list = new java.util.ArrayList<>(themes.entrySet());
            if (i < list.size()) { var v = list.get(i).getValue(); cmd("tp @s " + v.getX() + " " + (v.getY() + 1) + " " + v.getZ()); yaw = -90; pitch = 8; }
        }
        if (t >= 795 && t < 1300 && (t - 795) % 100 == 0) {
            int i = (t - 795) / 100;
            if (i < themes.size()) shot("e_cave" + i);
        }
        // the vault
        if (t == 1310) { mc.options.hideGui = false; mc.options.fov().set(70); cmd("tp @s 0 150 0"); cmd("fill -4 147 -4 8 147 8 stone"); cmd("tp @s 0 148 0"); yaw = -90; pitch = 5; cmd("clear @s"); cmd("jr gold 9000"); }
        if (t == 1380) { cmd("jr vaultvillager"); cmd("give @s iron_ingot 64"); cmd("give @s gold_ingot 64"); cmd("give @s diamond 64"); }
        if (t == 1420) cmd("jr vaultbox 0");
        if (t == 1450) server.execute(() -> {
            var p = p(server);
            Data.of(p).putInt("vwant", 0);
            Vault.open(p);
        });
        if (t == 1480) send("vault:give:" + find("vault_box"));
        if (t == 1500) { int i = find("vault_box"); mc.screen.mouseClicked(mc.screen.width / 2 - 100 + 19 + i * 18 + 8, Math.max(2, mc.screen.height / 2 - 118) + 210 + 8, 0); }
        if (t == 1520) { shot("f_keeper"); System.out.println("SHOT luck " + Vault.luck(mc.player.getInventory().getItem(find("vault_box")))); mc.setScreen(null); }
        if (t == 1530) server.execute(() -> {
            var p = p(server);
            p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
            var box = p.getInventory().getItem(findServer(p, "vault_box"));
            p.getInventory().selected = findServer(p, "vault_box");
            box.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        if (t == 1650) server.execute(() -> {
            var p = p(server);
            for (int i = 0; i < 36; i++) {
                var it = p.getInventory().getItem(i);
                if (Vault.rarity(it) >= 0) System.out.println("SHOT rolled " + it.getHoverName().getString() + " rarity=" + Vault.rarity(it) + " " + it.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA));
            }
            p.getInventory().clearContent();
            var r = p.getRandom();
            p.getInventory().setItem(0, Vault.make(0, 0, 4, r));
            p.getInventory().setItem(1, Vault.make(0, 1, 3, r));
            p.getInventory().setItem(2, Vault.make(0, 2, 2, r));
            p.getInventory().setItem(3, Vault.make(0, 3, 4, r));
            p.getInventory().setItem(4, Vault.make(1, 2, 3, r));
            p.getInventory().setItem(5, Vault.make(2, 1, 4, r));
            p.getInventory().setItem(6, Vault.make(2, 2, 2, r));
            p.getInventory().setItem(7, Vault.box(50));
            for (int i = 0; i < 4; i++)
                p.getInventory().armor.set(3 - i, Vault.make(3 + i, 0, 4, r));
            p.getInventory().selected = 0;
            System.out.println("SHOT omega str=" + Gear.total(p, Stat.STRENGTH) + " def=" + Gear.total(p, Stat.DEFENSE));
        });
        if (t == 1660) mc.player.getInventory().selected = 0;
        if (t == 1700) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 1720) { shot("g_inventory"); mc.setScreen(null); }
        if (t == 1730) { mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); mc.options.fov().set(40); yaw = -90; pitch = 8; }
        if (t == 1790) shot("h_armor");
        if (t == 1800) mc.stop();
    }

    private static final java.util.List<net.minecraft.core.BlockPos> mines = new java.util.ArrayList<>();
    private static net.minecraft.core.BlockPos chest, cave;
    private static final java.util.Map<String, net.minecraft.core.BlockPos> themes = new java.util.LinkedHashMap<>();

    private static net.minecraft.server.level.ServerPlayer p(net.minecraft.client.server.IntegratedServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static int findServer(net.minecraft.server.level.ServerPlayer p, String id) {
        for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).getItem().toString().endsWith(id)) return i;
        return 0;
    }
}
