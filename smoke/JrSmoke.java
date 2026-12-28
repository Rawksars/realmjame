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
public class JrSmoke {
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

    private static final List<Companion> friends = new ArrayList<>();
    private static TorrentTorment boss;

    private static void say(ServerPlayer p, String text) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.ServerChatEvent(p, text, net.minecraft.network.chat.Component.literal(text)));
    }

    private static void report(String when) {
        for (Companion c : friends) {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < c.pack.getContainerSize(); i++) if (!c.pack.getItem(i).isEmpty()) s.append(c.pack.getItem(i)).append(", ");
            System.out.println("SHOT STATE " + when + " " + c.who() + " " + c.order() + " alive=" + c.isAlive() + " hp=" + c.getHealth() + " at=" + c.blockPosition() + " pack=" + s);
        }
    }

    private static double ix, iy, iz;
    private static final List<net.minecraft.world.entity.Mob> pets = new ArrayList<>();

    private static void look(int delay, float y, float x) { then(delay, () -> { yaw = y; pitch = x; }); }

    /** stand at a place measured from the dungeon's middle floor */
    private static void view(String name, double x, double y, double z, float yw, float pt) {
        server(5, p -> cmd(p, "tp @s " + (ix + x) + " " + (iy + y) + " " + (iz - 46 + z)));
        then(2, () -> { yaw = yw; pitch = pt; });
        shot(50, name);
    }

    private static void where(String label) {
        server(1, p -> {
            for (var m : pets) System.out.println("SHOT MOB " + label + " " + m.getType().toShortString() + " y=" + String.format("%.2f", m.getY())
                    + " x=" + String.format("%.1f", m.getX()) + " z=" + String.format("%.1f", m.getZ()) + " wet=" + m.isInWater()
                    + " hp=" + m.getHealth() + " alive=" + m.isAlive());
        });
    }

    private static net.minecraft.world.entity.Mob summon(ServerPlayer p, String id, double x, double y, double z) {
        var m = (net.minecraft.world.entity.Mob) Creatures.TYPES.get(id).get().spawn(p.serverLevel(),
                net.minecraft.core.BlockPos.containing(x, y, z), net.minecraft.world.entity.MobSpawnType.COMMAND);
        m.setPersistenceRequired();
        pets.add(m);
        return m;
    }

    private static void golems(String when) {
        server(1, p -> { for (var g : p.serverLevel().getEntitiesOfClass(Golem.class, p.getBoundingBox().inflate(20)))
            System.out.println("SHOT GOLEM " + when + " " + String.format("%.3f %.3f %.3f", g.getX(), g.getY(), g.getZ()) + " push=" + g.isPushable()); });
    }

    private static void event(String id, int run, String shotName) {
        server(5, p -> cmd(p, "worldevent start " + id));
        server(run, p -> {
            var tagged = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48), x -> x.getPersistentData().contains("jr_event"));
            System.out.println("SHOT EVENT " + id + " on=" + Events.is(id) + " brought=" + tagged.size() + " hp=" + p.getHealth() + " food=" + p.getFoodData().getFoodLevel() + " fps=" + Minecraft.getInstance().getFps());
        });
        if (shotName != null) shot(1, shotName);
        server(2, p -> cmd(p, "worldevent stop"));
        server(5, p -> {
            var left = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48), x -> x.getPersistentData().contains("jr_event"));
            System.out.println("SHOT AFTER " + id + " left=" + left.size());
        });
    }

    private static void command(int delay, String c) { server(delay, p -> cmd(p, c)); }

    private static void set(int x, int y, int z, String state) { command(1, "setblock " + x + " " + y + " " + z + " " + state); }

    private static void items(int delay, String label) {
        server(delay, p -> {
            StringBuilder s = new StringBuilder();
            for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(-20, 140, -20, 30, 170, 30)))
                s.append(e.getItem().getCount()).append('x').append(e.getItem().getItem()).append('@').append(e.blockPosition().toShortString()).append("; ");
            StringBuilder on = new StringBuilder();
            for (var q : BlockPos.betweenClosed(-12, 150, -6, 16, 153, 12)) {
                var st = p.serverLevel().getBlockState(q);
                if (st.getBlock() instanceof Machines.Machine) on.append(st.getBlock().getDescriptionId().replace("block.jamesrealm.", ""))
                        .append(st.getValue(Machines.POWERED) ? "+" : "-").append(q.getX()).append(',').append(q.getZ()).append(' ');
            }
            System.out.println("SHOT STATE " + label + " items: " + s);
            System.out.println("SHOT STATE " + label + " power: " + on);
        });
    }

    private static void drop(int delay, double x, double y, double z, String item, int n) {
        command(delay, "summon minecraft:item " + x + " " + y + " " + z + " {Item:{id:\"" + item + "\",count:" + n + "},Motion:[0.0,0.0,0.0]}");
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "time set 6000");
        command(5, "gamemode creative");
        command(5, "tp @s 2 156 14 180 30");
        command(40, "fill -12 149 -6 16 149 12 minecraft:smooth_stone");
        // line one: a mana engine drives shafts, gears, a belt, a press and a second belt
        set(-8, 150, 0, "jamesrealm:mana_engine{charge:60000}");
        set(-7, 150, 0, "jamesrealm:shaft[axis=x]");
        set(-6, 150, 0, "jamesrealm:shaft[axis=x]");
        set(-5, 150, 0, "jamesrealm:gear[axis=z]");
        set(-4, 150, 0, "jamesrealm:gear[axis=z]");
        set(-3, 150, 0, "jamesrealm:conveyor[facing=east]");
        set(-2, 150, 0, "jamesrealm:conveyor[facing=east]");
        set(-1, 150, 0, "jamesrealm:press[facing=east]");
        set(0, 150, 0, "jamesrealm:conveyor[facing=east]");
        set(1, 150, 0, "jamesrealm:conveyor[facing=east]");
        set(2, 150, 0, "minecraft:smooth_stone_slab");
        // a fire press on its own engine
        set(6, 150, 0, "jamesrealm:mana_engine{charge:60000}");
        set(7, 150, 0, "jamesrealm:press[facing=south]{charge:32}");
        // water wheel turning a gear and shaft
        set(-6, 149, 6, "minecraft:water");
        set(-6, 150, 6, "jamesrealm:water_wheel[axis=z]");
        set(-5, 150, 6, "jamesrealm:shaft[axis=x]");
        set(-4, 150, 6, "jamesrealm:gear[axis=x]");
        // crank, not yet wound, and a shaft facing the wrong way
        set(2, 150, 6, "jamesrealm:shaft[axis=x]");
        set(1, 150, 6, "jamesrealm:hand_crank[facing=west]");
        set(5, 150, 6, "jamesrealm:mana_engine{charge:60000}");
        set(6, 150, 6, "jamesrealm:shaft[axis=z]");
        then(40, () -> {});
        items(1, "idle");
        drop(5, -2.5, 150.6, .5, "minecraft:iron_ingot", 3);
        drop(5, 7.5, 150.6, .5, "minecraft:raw_iron", 3);
        look(5, 180, 34);
        command(2, "tp @s -2 154 7 180 32");
        shot(40, "m0_line");
        shot(8, "m1_line");
        items(40, "working");
        then(100, () -> {});
        items(1, "done");
        command(5, "tp @s -5 153 11 180 24");
        look(2, 180, 22);
        shot(30, "m2_wheel");
        command(5, "tp @s 4 153 4 180 40");
        look(2, 180, 40);
        shot(30, "m3_close");
        // wind the crank
        server(5, p -> {
            var pos = new BlockPos(1, 150, 6);
            p.serverLevel().getBlockState(pos).useWithoutItem(p.serverLevel(), p,
                    new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.WEST, pos, false));
        });
        items(10, "cranked");
        items(90, "unwound");
        // what gets made at a table, and whether the ore is in the ground
        server(5, p -> {
            var level = p.serverLevel();
            for (String n : new String[]{"shaft", "gear", "hand_crank", "water_wheel", "conveyor", "press", "mana_engine"})
                System.out.println("SHOT STATE recipe " + n + " " + level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jamesrealm", n)).isPresent());
            int mana = 0, fire = 0;
            for (int cx = 2; cx < 6; cx++)
                for (int cz = 2; cz < 6; cz++) {
                    var chunk = level.getChunk(cx, cz);
                    for (var q : BlockPos.betweenClosed(cx * 16, -60, cz * 16, cx * 16 + 15, 45, cz * 16 + 15)) {
                        var st = chunk.getBlockState(q);
                        if (st.is(Machines.MANA_ORE.get())) mana++;
                        if (st.is(Machines.FIRE_ORE.get())) fire++;
                    }
                }
            System.out.println("SHOT STATE ore mana=" + mana + " fire=" + fire);
        });
        command(5, "gamemode survival");
        command(2, "clear @s");
        command(2, "give @s jamesrealm:shaft 6");
        command(2, "give @s jamesrealm:gear 4");
        command(2, "give @s jamesrealm:water_wheel");
        command(2, "give @s jamesrealm:press");
        command(2, "give @s jamesrealm:conveyor");
        command(2, "give @s jamesrealm:hand_crank");
        command(2, "give @s jamesrealm:mana_engine");
        command(2, "give @s jamesrealm:mana_crystal");
        command(2, "give @s jamesrealm:fire_crystal");
        then(10, () -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        shot(20, "m4_items");
        then(5, () -> Minecraft.getInstance().setScreen(null));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!started) {
            if (mc.screen instanceof TitleScreen && ++wait > 40) {
                started = true;
                build();
                mc.createWorldOpenFlows().createFreshLevel("smoke",
                        new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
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
