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
        if (t == 40) { mc.options.hideGui = true; }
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
                            if (open < 8 || !level.getBlockState(at.above()).isAir() || !level.getBlockState(at.above(2)).isAir()) continue;
                            var th = Caves.theme(level, at.getX(), at.getY(), at.getZ());
                            themes.putIfAbsent(th.title, at.immutable());
                        }
                    }
            }
            System.out.println("SHOT themes " + themes.keySet()); ready = true;
        });
        // move on only once the search has finished and the chunks have had time to draw
        if (ready && ++clock % 160 == 1) {
            var list = new java.util.ArrayList<>(themes.entrySet());
            int i = clock / 160;
            if (i >= list.size()) mc.stop();
            else { var v = list.get(i).getValue(); cmd("tp @s " + (v.getX() + 0.5) + " " + v.getY() + " " + (v.getZ() + 0.5)); yaw = -90; pitch = 8; }
        }
        if (ready && clock % 160 == 150 && clock / 160 < themes.size())
            shot("e_" + new java.util.ArrayList<>(themes.keySet()).get(clock / 160).replace(' ', '_').toLowerCase(java.util.Locale.ROOT));
    }

    private static final java.util.List<net.minecraft.core.BlockPos> mines = new java.util.ArrayList<>();
    private static volatile boolean ready;
    private static int clock;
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
