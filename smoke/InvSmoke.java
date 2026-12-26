package com.james.realm;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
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

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> {});
        System.out.println("SHOT " + name + " screen=" + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()));
    }

    private static void tooltips() {
        Minecraft mc = Minecraft.getInstance();
        int n = 0;
        for (ItemStack s : mc.player.getInventory().items) {
            if (s.isEmpty()) continue;
            s.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.Default.NORMAL);
            n++;
        }
        System.out.println("SHOT tooltips-ok " + n);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(1234L, true, false), WorldPresets::createNormalWorldDimensions, mc.screen);
            }
            return;
        }
        if (mc.player == null) return;
        t++;
        if (t == 40) {
            for (var id : BuiltInRegistries.ITEM.keySet())
                if (id.getNamespace().equals(JamesRealm.ID)) mc.player.connection.sendCommand("give @s " + id);
            for (String s : new String[]{"diamond_sword", "bow", "netherite_chestplate", "iron_pickaxe", "anvil", "bread"})
                mc.player.connection.sendCommand("give @s " + s);
        }
        if (t == 140) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 200) { shot("inventory"); tooltips(); }
        if (t == 220) PacketDistributor.sendToServer(new Net.Action(3));
        if (t == 300) shot("stats");
        if (t == 310) mc.setScreen(null);
        if (t == 320) PacketDistributor.sendToServer(new Net.Text("book"));
        if (t == 400) shot("book");
        if (t == 410) mc.setScreen(null);
        if (t == 420) mc.setScreen(new InventoryScreen(mc.player));
        if (t == 480) shot("inventory_again");
        if (t == 500) mc.stop();
    }
}
