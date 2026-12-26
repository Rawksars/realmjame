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
        if (t == 20) {
            cmd("gamerule doMobSpawning false");
            cmd("time set 6000");
            cmd("xp add @s 200 levels");
            cmd("give @s diamond_sword");
            cmd("give @s lapis_lazuli 64");
            cmd("give @s cobblestone 64");
            cmd("give @s diamond 5");
            cmd("give @s jamesrealm:speed_talisman");
            cmd("give @s jamesrealm:bat_ring");
            cmd("jr gold 5000");
            cmd("setblock ~2 ~ ~ enchanting_table");
        }
        if (t == 80) mc.player.getInventory().selected = 0;
        if (t == 120) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 160) shot("a_inventory");
        if (t == 170) send("shop");
        if (t == 200) { shot("b_shop"); report("before-sell"); send("shop:sell:" + find("cobblestone") + ":stack"); }
        if (t == 240) { report("after-sell"); send("bag:upgrade"); send("bag:equip:" + find("speed_talisman")); }
        if (t == 260) send("bag:equip:" + find("bat_ring"));
        if (t == 300) { shot("c_bag"); report("bag"); mc.setScreen(null); }
        if (t == 310) cmd("jr alltrinkets");
        if (t == 340) send("bag");
        if (t == 380) { shot("d_bag_full"); report("all"); mc.setScreen(null); }
        if (t >= 390 && t < 420) send("ench:0:" + (t < 402 ? "sharpness" : t < 414 ? "critical" : "first_strike"));
        if (t == 430 || t == 500) {
            final String tag = t == 430 ? "enchanted" : "plain";
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                if (tag.equals("plain")) p.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
                var mob = EntityType.IRON_GOLEM.spawn(p.serverLevel(), p.blockPosition().offset(0, 0, 2), MobSpawnType.EVENT);
                mob.setNoAi(true);
                float before = mob.getHealth();
                p.attack(mob);
                System.out.println("SHOT hit " + tag + " " + (before - mob.getHealth()) + " of " + before);
                mob.discard();
            });
        }
        if (t == 540) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 640) shot("a_inventory");
        if (t == 660) mc.stop();
    }
}
