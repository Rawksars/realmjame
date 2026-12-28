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

    private static void count(int delay, String label) {
        server(delay, p -> {
            var l = p.serverLevel();
            int lit = 0, rails = 0, pistons = 0;
            for (var q : BlockPos.betweenClosed(20, 150, -4, 60, 150, 4)) {
                var st = l.getBlockState(q);
                if (st.is(net.minecraft.world.level.block.Blocks.PISTON) && st.getValue(net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED)) pistons++;
                if (st.is(net.minecraft.world.level.block.Blocks.REDSTONE_LAMP) && st.getValue(net.minecraft.world.level.block.RedstoneLampBlock.LIT)) lit++;
                if (st.is(net.minecraft.world.level.block.Blocks.POWERED_RAIL) && st.getValue(net.minecraft.world.level.block.PoweredRailBlock.POWERED)) rails++;
            }
            var shaft = l.getBlockState(new BlockPos(30, 150, 6));
            var zombies = l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new net.minecraft.world.phys.AABB(-40, 140, -40, 80, 170, 60));
            System.out.println("SHOT STATE " + label + " lamps=" + lit + " rails=" + rails + " pistons=" + pistons + " farShaftPowered=" + (shaft.getBlock() instanceof Machines.Machine && shaft.getValue(Machines.POWERED))
                    + " zombies=" + zombies.stream().map(z -> (int) z.getHealth()).toList() + " hp=" + p.getHealth() + " at=" + p.blockPosition().toShortString());
        });
    }

    private static void core(int delay, BlockPos pos, net.minecraft.world.item.Item item, int n) {
        server(delay, p -> {
            var l = p.serverLevel();
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
            var was = p.getMainHandItem();
            for (int i = 0; i < n; i++) {
                var stack = new net.minecraft.world.item.ItemStack(item);
                if (item == Machines.WAND.get()) stack = was.copy();
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                l.getBlockState(pos).useItemOn(stack, l, p, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
            }
        });
    }

    private static void touch(int delay, BlockPos pos) {
        server(delay, p -> {
            var l = p.serverLevel();
            var part = l.getBlockEntity(pos) instanceof Machines.Part q ? q : null;
            if (part == null) { System.out.println("SHOT FAIL no core at " + pos.toShortString()); return; }
            System.out.println("SHOT STATE use " + pos.toShortString() + " -> " + part.use(l, pos));
        });
    }

    private static void wand(int delay, BlockPos a, BlockPos b, BlockPos... route) {
        server(delay, p -> {
            var stack = new net.minecraft.world.item.ItemStack(Machines.WAND.get());
            var t = new net.minecraft.nbt.CompoundTag();
            t.putLong("a", a.asLong());
            t.putLong("b", b.asLong());
            t.putLongArray("route", java.util.Arrays.stream(route).mapToLong(BlockPos::asLong).toArray());
            net.minecraft.world.item.component.CustomData.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack, t);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        });
    }

    private static void probe(int delay, String label, BlockPos from, BlockPos to) {
        server(delay, p -> {
            var l = p.serverLevel();
            java.util.Map<String, Integer> found = new java.util.TreeMap<>();
            int minY = 999, maxY = -999, minX = 999, maxX = -999;
            for (var q : BlockPos.betweenClosed(from, to)) {
                var st = l.getBlockState(q);
                if (st.isAir()) continue;
                found.merge(st.getBlock().getDescriptionId().replaceAll(".*\\.", ""), 1, Integer::sum);
                minY = Math.min(minY, q.getY()); maxY = Math.max(maxY, q.getY()); minX = Math.min(minX, q.getX()); maxX = Math.max(maxX, q.getX());
            }
            var chest = new StringBuilder();
            for (var q : BlockPos.betweenClosed(from, to))
                if (l.getBlockEntity(q) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c) chest.append(c.getItem(0));
            var drops = l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(from), net.minecraft.world.phys.Vec3.atLowerCornerOf(to)));
            System.out.println("SHOT STATE " + label + " x=" + minX + ".." + maxX + " y=" + minY + ".." + maxY + " " + found + " chest=" + chest + " drops=" + drops.size() + " player=" + p.blockPosition().toShortString() + " ground=" + p.onGround());
        });
    }

    private static void tie(int delay, int ax, int az, int bx, int bz) {
        server(delay, p -> System.out.println("SHOT STATE tie " + ax + "," + az + "-" + bx + "," + bz + " " + Weave.tie(p.serverLevel(), new BlockPos(ax, 150, az), new BlockPos(bx, 150, bz))));
    }

    private static void weave(int delay, String label) {
        server(delay, p -> {
            var l = p.serverLevel();
            var s = new StringBuilder("SHOT STATE " + label);
            for (var q : BlockPos.betweenClosed(20, 150, 14, 34, 150, 30))
                if (l.getBlockEntity(q) instanceof Machines.Part part)
                    s.append(" | ").append(l.getBlockState(q).getBlock().getDescriptionId().replace("block.jamesrealm.", "")).append(' ').append(q.getX()).append(',').append(q.getZ())
                            .append(" m=").append(part.magic).append(" st=").append(part.strain).append(' ').append(part.demand).append('/').append(part.supply).append(" links=").append(part.links.size())
                            .append(part.held.isEmpty() ? "" : " held=" + part.held + part.held.getTagEnchantments().keySet().stream().map(h -> h.getRegisteredName()).toList());
            if (l.getBlockEntity(new BlockPos(28, 150, 26)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity c) s.append(" | chest=").append(c.getItem(0));
            s.append(" | items=").append(l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(18, 149, 12, 40, 156, 34)).stream().map(e -> e.getItem().toString()).toList());
            System.out.println(s);
        });
    }

    private static void build() {
        command(20, "gamerule doMobSpawning false");
        command(2, "gamerule doDaylightCycle false");
        command(2, "gamerule doWeatherCycle false");
        command(2, "time set 6000");
        command(5, "gamemode creative");
        command(5, "tp @s 8 158 24 180 25");
        command(40, "fill -24 149 -16 62 149 34 minecraft:smooth_stone");
        // the nexus
        command(2, "fill -1 150 -1 1 150 1 jamesrealm:nexus_casing");
        for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) command(1, "fill " + x + " 151 " + z + " " + x + " 152 " + z + " jamesrealm:nexus_casing");
        set(0, 151, 0, "jamesrealm:nexus_core");
        // far off: lamps, rails, and a lone shaft
        command(2, "fill 24 150 -2 34 150 -2 minecraft:redstone_lamp");
        command(2, "fill 24 150 2 34 150 2 minecraft:powered_rail[shape=east_west]");
        set(30, 150, 6, "jamesrealm:shaft[axis=x]");
        command(2, "fill 36 150 0 40 150 0 minecraft:piston[facing=up]");
        count(20, "before");
        touch(2, new BlockPos(0, 151, 0));
        core(2, new BlockPos(0, 151, 0), Machines.MANA_CRYSTAL.get(), 2);
        core(2, new BlockPos(0, 151, 0), Machines.STORM_CRYSTAL.get(), 2);
        count(60, "nexus");
        touch(2, new BlockPos(0, 151, 0));
        look(2, 180, 6);
        command(2, "tp @s 0 153 14 180 -4");
        shot(40, "n0_nexus");
        command(2, "tp @s 12 156 18 160 14");
        look(2, 140, 14);
        shot(30, "n1_nexus_far");
        // font, spout, coil
        set(-14, 150, 4, "jamesrealm:life_font{charge:6000}");
        command(2, "fill -12 149 12 -8 149 16 minecraft:farmland[moisture=7]");
        command(2, "fill -12 150 12 -8 150 16 minecraft:wheat[age=6]");
        set(-10, 149, 14, "minecraft:water");
        set(-10, 150, 14, "jamesrealm:verdant_spout{charge:6000}");
        set(14, 150, 14, "jamesrealm:storm_coil{charge:6000}");
        command(2, "summon minecraft:zombie 17 150 14 {NoAI:1b,PersistenceRequired:1b}");
        command(2, "time set 14000");
        command(2, "gamemode survival");
        command(2, "tp @s -12 150 5 90 20");
        command(2, "damage @s 12 minecraft:generic");
        count(2, "hurt");
        then(200, () -> {});
        count(1, "after200");
        probe(1, "farm", new BlockPos(-12, 150, 12), new BlockPos(-8, 150, 16));
        command(2, "gamemode creative");
        command(2, "time set 6000");
        command(2, "tp @s -6 154 20 140 30");
        look(2, 140, 30);
        shot(30, "a0_farm");
        command(2, "tp @s -9 153 8 120 28");
        look(2, 120, 28);
        shot(30, "a1_font");
        command(2, "tp @s 11 153 19 215 25");
        look(2, 215, 25);
        shot(30, "a2_coil");
        // ---- the weave ----
        command(2, "kill @e[type=item]");
        command(2, "fill 20 150 14 34 150 30 minecraft:air");
        set(22, 150, 18, "jamesrealm:mana_well{charge:60000,aspect:0}");
        set(22, 150, 22, "jamesrealm:mana_well{charge:60000,aspect:1}");
        set(26, 150, 20, "jamesrealm:mana_prism");
        set(30, 150, 18, "jamesrealm:arcane_hammer[facing=east]");
        set(30, 150, 23, "jamesrealm:infusion_altar");
        set(27, 150, 26, "jamesrealm:spirit_hands[facing=east]");
        set(26, 150, 26, "minecraft:chest{Items:[{Slot:0b,id:\"minecraft:cobblestone\",count:5}]}");
        set(28, 150, 26, "minecraft:chest");
        tie(5, 22, 18, 26, 20);
        tie(1, 22, 22, 26, 20);
        tie(1, 26, 20, 30, 18);
        tie(1, 26, 20, 30, 23);
        tie(1, 26, 20, 27, 26);
        server(2, p -> {
            var pos = new BlockPos(30, 150, 23);
            var part = (Machines.Part) p.serverLevel().getBlockEntity(pos);
            part.held = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
            part.sync();
        });
        drop(20, 30.5, 150.6, 18.5, "minecraft:raw_iron", 4);
        look(2, 180, 30);
        command(2, "tp @s 26 154 33 180 24");
        look(2, 180, 24);
        shot(30, "w0_weave");
        shot(10, "w1_weave");
        command(2, "tp @s 33 153 28 140 30");
        look(2, 140, 30);
        shot(10, "w2_close");
        command(2, "tp @s 30.5 152 21 180 38");
        look(2, 180, 38);
        shot(20, "c0_hammer");
        shot(8, "c1_hammer");
        command(2, "tp @s 30.5 152 26 180 38");
        shot(20, "c2_altar");
        command(2, "tp @s 27.5 152 29 180 38");
        server(2, p -> {
            var c = (net.minecraft.world.level.block.entity.ChestBlockEntity) p.serverLevel().getBlockEntity(new BlockPos(26, 150, 26));
            c.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BLOCK, 64));
        });
        shot(30, "c3_hands");
        shot(9, "c4_hands");
        server(2, p -> {
            var part = (Machines.Part) p.serverLevel().getBlockEntity(new BlockPos(26, 150, 20));
            part.dye = 0xFF30A0;
            part.sync();
        });
        command(2, "tp @s 24 153 27 205 28");
        look(2, 205, 28);
        shot(20, "c5_dyed");
        look(2, 180, 30);
        then(100, () -> {});
        weave(1, "weave");
        // too little: a third heavy drinker on one well
        set(22, 150, 22, "minecraft:air");
        set(34, 150, 23, "jamesrealm:infusion_altar");
        set(34, 150, 18, "jamesrealm:arcane_hammer");
        tie(5, 30, 23, 34, 23);
        tie(1, 30, 18, 34, 18);
        weave(40, "overdrawn");
        shot(2, "w3_over");
        then(360, () -> {});
        weave(1, "after_snap");
        // too much
        for (int i = 0; i < 4; i++) set(20, 150, 14 + i * 2, "jamesrealm:mana_well{charge:60000,aspect:0}");
        for (int i = 0; i < 4; i++) tie(2, 20, 14 + i * 2, 22, 18);
        weave(40, "overfed");
        set(24, 150, 16, "jamesrealm:mana_lantern");
        set(24, 150, 14, "jamesrealm:mana_lantern");
        tie(5, 22, 18, 24, 16);
        tie(1, 22, 18, 24, 14);
        weave(40, "lanterns");
        // a leak's moth, and a unicorn
        command(2, "summon jamesrealm:mana_moth 26 152 20");
        weave(30, "moth");
        command(2, "summon jamesrealm:unicorn 18 150 30 {NoAI:1b,Rotation:[45f,0f]}");
        command(2, "time set 6000");
        command(2, "tp @s 15.5 151 32.5 225 12");
        look(2, 225, 12);
        shot(30, "u0_unicorn");
        server(2, p -> {
            var u = p.serverLevel().getEntitiesOfClass(Unicorn.class, p.getBoundingBox().inflate(20)).get(0);
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHEARS));
            u.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            System.out.println("SHOT STATE sheared " + p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, u.getBoundingBox().inflate(3)).stream().map(e -> e.getItem().toString()).toList());
        });
        // ---- the dome, well away from the rest ----
        command(2, "tp @s 0 156 90 0 20");
        command(40, "fill -40 149 50 40 149 130 minecraft:smooth_stone");
        server(5, p -> {
            var l = p.serverLevel();
            for (int i = -6; i <= 6; i++) for (var q : new BlockPos[]{new BlockPos(i, 150, 84), new BlockPos(i, 150, 96), new BlockPos(-6, 150, 90 + i), new BlockPos(6, 150, 90 + i)})
                l.setBlock(q, Machines.HAIR.get().defaultBlockState(), 3);
        });
        set(0, 150, 84, "jamesrealm:ward_stone");
        set(0, 150, 90, "jamesrealm:mana_well{charge:60000,aspect:0}");
        touch(10, new BlockPos(0, 150, 84));
        tie(2, 0, 90, 0, 84);
        command(2, "time set 14000");
        command(2, "summon minecraft:zombie 10 150 92 {PersistenceRequired:1b}");
        command(2, "summon minecraft:zombie 0 150 126 {PersistenceRequired:1b}");
        for (int k = 0; k < 8; k++) server(12, p -> {
            var l = p.serverLevel();
            var s0 = l.getBlockState(new BlockPos(0, 150, 84));
            var part = (Machines.Part) l.getBlockEntity(new BlockPos(0, 150, 84));
            var zs = l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new net.minecraft.world.phys.AABB(-60, 140, 30, 60, 180, 150));
            System.out.println("SHOT STATE wardtick powered=" + s0.getValue(Machines.POWERED) + " live=" + part.live + " z=" + zs.stream().map(z -> z.getId() + "@" + z.blockPosition().toShortString()).toList()
                    + " covers=" + Ward.covers(l, new net.minecraft.world.phys.Vec3(10, 150, 92)) + " ticking=" + l.isPositionEntityTicking(new BlockPos(0, 150, 84)));
        });
        server(2, p -> {
            var l = p.serverLevel();
            var zs = l.getEntitiesOfClass(net.minecraft.world.entity.monster.Zombie.class, new net.minecraft.world.phys.AABB(-60, 140, 30, 60, 180, 150));
            var part = (Machines.Part) l.getBlockEntity(new BlockPos(0, 150, 84));
            System.out.println("SHOT STATE dome zombiesDist=" + zs.stream().map(z -> (int) Math.sqrt(z.distanceToSqr(.5, 150, 84.5))).toList() + " shield=" + part.shield + " magic=" + part.magic);
        });
        touch(1, new BlockPos(0, 150, 84));
        command(2, "gamemode creative");
        command(2, "tp @s 0 153 100 180 -5");
        look(2, 180, -5);
        shot(30, "d0_inside");
        command(2, "tp @s 45 172 125 135 18");
        look(2, 135, 18);
        shot(30, "d1_outside");
        command(2, "tp @s 4 153 95 160 40");
        look(2, 160, 40);
        shot(20, "d2_ring");
        server(2, p -> {
            var l = p.serverLevel();
            for (String n : new String[]{"thread_spool", "mana_well", "mana_prism", "mana_lantern", "arcane_hammer", "spirit_hands", "infusion_altar", "ward_stone", "unicorn_hair"})
                System.out.println("SHOT STATE recipe " + n + " " + l.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jamesrealm", n)).isPresent());
        });
        command(2, "time set 6000");
        command(2, "kill @e[type=minecraft:zombie]");
        // a flying build: a deck with a chest, a lantern, a torch and a machine on it
        command(2, "fill 6 154 24 12 154 30 minecraft:oak_planks");
        set(7, 155, 25, "minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:7}]}");
        set(11, 155, 25, "minecraft:lantern");
        set(7, 155, 29, "minecraft:torch");
        set(11, 155, 29, "jamesrealm:mana_engine{charge:60000}");
        set(9, 155, 30, "jamesrealm:lift_core");
        wand(5, new BlockPos(6, 154, 24), new BlockPos(12, 156, 30), new BlockPos(9, 167, 30), new BlockPos(29, 167, 30));
        core(2, new BlockPos(9, 155, 30), Machines.WAND.get(), 1);
        core(2, new BlockPos(9, 155, 30), Machines.MANA_CRYSTAL.get(), 1);
        core(2, new BlockPos(9, 155, 30), Machines.AERO_CRYSTAL.get(), 1);
        command(2, "gamemode survival");
        command(2, "tp @s 9.5 155 27.5 180 20");
        look(2, 180, 20);
        probe(10, "deck0", new BlockPos(0, 154, 20), new BlockPos(40, 172, 34));
        touch(2, new BlockPos(9, 155, 30));
        then(45, () -> {});
        probe(1, "deck1", new BlockPos(0, 153, 20), new BlockPos(40, 172, 34));
        shot(1, "f0_rising");
        then(150, () -> {});
        probe(1, "deck2", new BlockPos(0, 153, 20), new BlockPos(45, 172, 34));
        shot(1, "f1_flying");
        command(2, "gamemode creative");
        command(2, "tp @s 14 170 52 180 16");
        look(2, 180, 16);
        shot(20, "f2_outside");
        // the pylon: lift a lump of land with a tree on it
        command(2, "fill -22 150 -12 -16 151 -6 minecraft:dirt");
        command(2, "fill -22 152 -12 -16 152 -6 minecraft:grass_block");
        command(2, "fill -19 153 -9 -19 156 -9 minecraft:oak_log");
        command(2, "fill -21 156 -11 -17 157 -7 minecraft:oak_leaves[persistent=true] keep");
        set(-17, 153, -7, "jamesrealm:sky_pylon");
        wand(5, new BlockPos(-22, 150, -12), new BlockPos(-16, 157, -6));
        core(2, new BlockPos(-17, 153, -7), Machines.WAND.get(), 1);
        touch(5, new BlockPos(-17, 153, -7));
        then(200, () -> {});
        probe(1, "land", new BlockPos(-24, 150, -14), new BlockPos(-14, 186, -4));
        command(2, "tp @s -2 170 14 130 8");
        look(2, 130, 8);
        shot(30, "p0_land");
        server(5, p -> {
            var level = p.serverLevel();
            for (String n : new String[]{"storm_coil", "life_font", "verdant_spout", "nexus_casing", "nexus_core", "lift_core", "sky_pylon", "route_wand"})
                System.out.println("SHOT STATE recipe " + n + " " + level.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("jamesrealm", n)).isPresent());
            var ores = new net.minecraft.world.level.block.Block[]{Machines.STORM_ORE.get(), Machines.AERO_ORE.get(), Machines.LIFE_ORE.get(), Machines.NATURE_ORE.get()};
            int[] n = new int[4];
            for (int cx = 6; cx < 10; cx++)
                for (int cz = 6; cz < 10; cz++) {
                    var chunk = level.getChunk(cx, cz);
                    for (var q : BlockPos.betweenClosed(cx * 16, -32, cz * 16, cx * 16 + 15, 140, cz * 16 + 15))
                        for (int i = 0; i < 4; i++) if (chunk.getBlockState(q).is(ores[i])) n[i]++;
                }
            System.out.println("SHOT STATE ore " + java.util.Arrays.toString(n));
        });
        command(2, "clear @s");
        for (String n : new String[]{"nexus_casing", "nexus_core", "route_wand", "lift_core", "sky_pylon", "storm_coil", "life_font", "verdant_spout",
                "storm_crystal", "aero_crystal", "life_crystal", "nature_crystal", "storm_crystal_ore", "aero_crystal_ore", "life_crystal_ore", "nature_crystal_ore"})
            command(1, "give @s jamesrealm:" + n);
        command(2, "gamemode survival");
        then(10, () -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player)));
        shot(20, "i0_items");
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
