package jcm.realwaves;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;

public class Waves implements ClientModInitializer {
    private static final double WIND_X = 0.83, WIND_Z = 0.55; // swell direction
    private static final int RANGE = 40;

    private static final class Ripple {
        final double x, y, z, power;
        int age;
        Ripple(double x, double y, double z, double power) {
            this.x = x; this.y = y; this.z = z; this.power = power;
        }
    }

    private final List<Ripple> ripples = new ArrayList<>();
    private boolean wasInWater;
    private double lastFall;
    private long time;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) { ripples.clear(); wasInWater = false; return; }
        if (mc.isPaused()) return;
        time++;
        splash(player);
        spread(level);
        ocean(level, player);
    }

    // jumping in starts a ring wave, in any water
    private void splash(LocalPlayer p) {
        boolean inWater = p.isInWater();
        if (inWater && !wasInWater && lastFall < -0.2) {
            ripples.add(new Ripple(p.getX(), Math.floor(p.getY()) + 0.95, p.getZ(),
                                   Math.min(-lastFall, 1.5)));
        }
        wasInWater = inWater;
        lastFall = p.getDeltaMovement().y;
    }

    private void spread(ClientLevel level) {
        ripples.removeIf(r -> ++r.age > 20 + r.power * 30);
        for (Ripple r : ripples) {
            double radius = r.age * 0.22;
            int points = (int) Math.min(80, 12 + radius * 8);
            for (int i = 0; i < points; i++) {
                double a = Math.PI * 2 * i / points;
                double x = r.x + Math.cos(a) * radius, z = r.z + Math.sin(a) * radius;
                if (!isSurface(level, x, r.y, z)) continue;
                level.addParticle(ParticleTypes.FISHING, x, r.y, z,
                                  Math.cos(a) * 0.04, 0.01, Math.sin(a) * 0.04);
                if (r.age < 8 && i % 3 == 0)
                    level.addParticle(ParticleTypes.SPLASH, x, r.y + 0.1, z, 0, 0.1 * r.power, 0);
            }
        }
    }

    // rolling crest lines, ocean biomes only: no lakes, ponds or rivers
    private void ocean(ClientLevel level, LocalPlayer p) {
        double y = level.getSeaLevel() - 0.08;
        if (Math.abs(p.getY() - y) > 48) return;
        double strength = level.isRaining() ? 1.6 : 1.0;
        double centre = p.getX() * WIND_X + p.getZ() * WIND_Z;
        double across = p.getZ() * WIND_X - p.getX() * WIND_Z;
        double drift = (time * 0.15) % 14.0;

        for (double line = Math.floor((centre - RANGE) / 14) * 14 + drift; line < centre + RANGE; line += 14) {
            for (int s = -RANGE; s <= RANGE; s += 2) {
                double side = across + s + level.getRandom().nextDouble() * 2;
                double bend = Math.sin(side * 0.17) * 1.8;
                double x = (line + bend) * WIND_X - side * WIND_Z;
                double z = (line + bend) * WIND_Z + side * WIND_X;
                if (level.getRandom().nextFloat() > 0.35 * strength) continue;
                BlockPos pos = BlockPos.containing(x, y, z);
                if (!level.getBiome(pos).is(BiomeTags.IS_OCEAN) || !isSurface(level, x, y, z)) continue;
                level.addParticle(ParticleTypes.FISHING, x, y, z, WIND_X * 0.15, 0.01, WIND_Z * 0.15);
                if (level.getRandom().nextFloat() < 0.04 * strength)
                    level.addParticle(ParticleTypes.SPLASH, x, y + 0.15, z, 0, 0.1, 0);
            }
        }
    }

    private static boolean isSurface(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y - 0.3, z);
        return level.getFluidState(pos).is(FluidTags.WATER) && level.getBlockState(pos.above()).isAir();
    }
}
