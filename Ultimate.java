package ua.mod.aegis;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

@Mod.EventBusSubscriber(modid = AegisMod.ID)
public class Ultimate {
    static final int SLAM = 20, BUILD_STEP = 3, CASTLE_LIFE = 400, COOLDOWN = 600;
    static final int R = 9, TOP = 12;

    private static class Castle {
        final ServerLevel level; final BlockPos center; final ServerPlayer caster;
        final Map<BlockPos, BlockState> old = new LinkedHashMap<>();
        int age;
        Castle(ServerPlayer p) { level = p.serverLevel(); center = p.blockPosition(); caster = p; }
    }

    private static final List<Castle> ACTIVE = new ArrayList<>();

    public static void tryStart(ServerPlayer p) {
        boolean holds = p.getMainHandItem().is(AegisMod.SHIELD.get()) || p.getOffhandItem().is(AegisMod.SHIELD.get());
        if (!holds || !p.onGround() || p.isSpectator() || p.getCooldowns().isOnCooldown(AegisMod.SHIELD.get())) return;
        p.getCooldowns().addCooldown(AegisMod.SHIELD.get(), COOLDOWN);
        ACTIVE.add(new Castle(p));
        Net.broadcast(p);
        p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 2f, 0.7f);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        for (Iterator<Castle> it = ACTIVE.iterator(); it.hasNext(); ) {
            Castle c = it.next();
            c.age++;
            double x = c.center.getX() + 0.5, y = c.center.getY() + 0.2, z = c.center.getZ() + 0.5;
            if (c.age == SLAM) {
                if (!c.caster.isAlive()) { it.remove(); continue; }
                c.level.playSound(null, c.center, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 2f, 0.5f);
                c.level.playSound(null, c.center, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.5f, 0.8f);
                c.level.sendParticles(ParticleTypes.FLASH, x, y + 1, z, 2, 0, 0, 0, 0);
                c.level.sendParticles(ParticleTypes.END_ROD, x, y, z, 250, 1, 0.1, 1, 0.4);
            }
            int rel = c.age - SLAM - 4;
            if (rel >= 0 && rel % BUILD_STEP == 0 && rel / BUILD_STEP <= TOP) buildLayer(c, rel / BUILD_STEP);
            if (c.age >= CASTLE_LIFE) { restore(c); it.remove(); }
        }
    }

    private static void buildLayer(Castle c, int h) {
        for (int dx = -R - 2; dx <= R + 2; dx++) {
            for (int dz = -R - 2; dz <= R + 2; dz++) {
                BlockState s = design(dx, h, dz);
                if (s == null) continue;
                BlockPos pos = c.center.offset(dx, h, dz);
                BlockState was = c.level.getBlockState(pos);
                // Замінюємо лише повітря, траву тощо: чужі будівлі не чіпаємо
                if (!was.canBeReplaced() || !was.getFluidState().isEmpty()) continue;
                if (!c.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(pos)).isEmpty()) continue;
                c.old.put(pos, was);
                c.level.setBlock(pos, s, 18);
                if (c.level.random.nextInt(5) == 0) {
                    c.level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                            3, 0.3, 0.3, 0.3, 0.05);
                }
            }
        }
        c.level.playSound(null, c.center, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 3f, 0.6f + h * 0.08f);
    }

    /** Власний дизайн замку: мур, ворота на півдні, 4 круглі вежі з дахами. */
    private static BlockState design(int x, int h, int z) {
        int ax = Math.abs(x), az = Math.abs(z);
        int tx = ax - R, tz = az - R;
        int d = tx * tx + tz * tz;
        if (d <= 5) { // вежа
            if (h <= 8) return (h == 4 || h == 8) ? Blocks.BLUE_CONCRETE.defaultBlockState()
                    : Blocks.QUARTZ_BRICKS.defaultBlockState();
            int roof = 12 - h; // дах звужується
            if (roof >= 0 && d <= roof) return h == 12 ? Blocks.SEA_LANTERN.defaultBlockState()
                    : Blocks.BLUE_CONCRETE.defaultBlockState();
            return null;
        }
        if (Math.max(ax, az) != R) return null;
        if (z == R && ax <= 1 && h <= 3) return null; // ворота
        if (h <= 4) {
            if ((ax == 4 || az == 4) && h >= 1 && h <= 3) return Blocks.BLUE_CONCRETE.defaultBlockState();
            return Blocks.QUARTZ_BLOCK.defaultBlockState();
        }
        if (h == 5) return (x + z) % 2 == 0 ? Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState() : null;
        return null;
    }

    private static void restore(Castle c) {
        List<BlockPos> keys = new ArrayList<>(c.old.keySet());
        Collections.reverse(keys);
        for (BlockPos pos : keys) {
            c.level.setBlock(pos, c.old.get(pos), 18);
            if (c.level.random.nextInt(8) == 0) {
                c.level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        1, 0.2, 0.2, 0.2, 0.02);
            }
        }
    }

    private static boolean isCastle(Object level, BlockPos pos) {
        for (Castle c : ACTIVE) if (c.level == level && c.old.containsKey(pos)) return true;
        return false;
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (isCastle(e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        e.getAffectedBlocks().removeIf(pos -> isCastle(e.getLevel(), pos));
    }

    @SubscribeEvent
    public static void onStop(ServerStoppingEvent e) {
        ACTIVE.forEach(Ultimate::restore);
        ACTIVE.clear();
    }
}
