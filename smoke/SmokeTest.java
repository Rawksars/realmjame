package com.james.horizon;

import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = LastHorizon.ID)
public class SmokeTest {
    private static Land.Grid up, down;
    private static State s;
    private static int ticks;
    private static long worst;

    @SubscribeEvent
    public static void start(ServerStartedEvent e) {
        s = State.of(e.getServer());
        s.hx = 0; s.hz = 0;
        up = new Land.Grid(0, 0, s.tx, s.tz);
        down = new Land.Grid(s.tx, s.tz, 0, 0);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (up == null) return;
        ticks++;
        long t = System.nanoTime();
        ServerLevel terra = e.getServer().getLevel(Director.TERRA), over = e.getServer().overworld();
        if (!up.ready) {
            if (up.prepare(terra)) { War.build(terra, s); up.build(terra); }
        } else if (!down.ready) {
            if (down.prepare(over)) down.build(over);
        } else {
            byte[] data = up.pack();
            Land.Layer[] layers = Land.unpack(data);
            int alive = 0;
            for (int i = 0; i < 4; i++) if (War.alive(terra, s, i)) alive++;
            int lo = 999, hi = -999;
            for (short g : layers[0].ground) { lo = Math.min(lo, g); hi = Math.max(hi, g); }
            System.out.println("SMOKE_OK ticks=" + ticks + " bytes=" + data.length + "/" + down.pack().length
                    + " cannons=" + alive + " height=" + lo + ".." + hi + " worstTickMs=" + worst / 1000000
                    + " anchorY=" + s.cannonY[0]);
            up = null;
            e.getServer().halt(false);
        }
        worst = Math.max(worst, System.nanoTime() - t);
    }
}
