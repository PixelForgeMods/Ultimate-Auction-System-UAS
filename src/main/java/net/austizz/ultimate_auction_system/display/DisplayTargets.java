package net.austizz.ultimate_auction_system.display;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.austizz.ultimate_auction_system.UltimateAuctionSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** A transient index per level. Only loaded roots are indexed, never the cells of a box. */
public final class DisplayTargets {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, UltimateAuctionSystem.MODID);
    private static final Supplier<AttachmentType<DisplayTargets>> INDEX =
            TYPES.register("display_targets", () -> AttachmentType.builder(DisplayTargets::new).build());

    private final Long2ObjectOpenHashMap<List<AuctionDisplayBlockEntity>> chunks = new Long2ObjectOpenHashMap<>();

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }

    public static DisplayTargets of(Level level) {
        return level.getData(INDEX.get());
    }

    void add(AuctionDisplayBlockEntity display) {
        var roots = chunks.computeIfAbsent(ChunkPos.asLong(display.getBlockPos()), ignored -> new ArrayList<>());
        if (!roots.contains(display)) roots.add(display);
    }

    void remove(AuctionDisplayBlockEntity display) {
        long key = ChunkPos.asLong(display.getBlockPos());
        var roots = chunks.get(key);
        if (roots != null && roots.remove(display) && roots.isEmpty()) chunks.remove(key);
    }

    public static AuctionDisplayBlockEntity targeted(Player player, BlockPos expected) {
        double reach = player.blockInteractionRange();
        var target = of(player.level()).pick(player.getEyePosition(), player.getViewVector(1), reach,
                player.pick(reach, 1, false));
        return target != null && target.getBlockPos().equals(expected) ? target : null;
    }

    public AuctionDisplayBlockEntity pick(Vec3 eye, Vec3 direction, double reach, HitResult vanillaHit) {
        if (chunks.isEmpty() || reach <= 0) return null;
        Vec3 end = eye.add(direction.scale(reach + 1.0E-6));
        double limit = vanillaHit.getType() == HitResult.Type.MISS ? reach * reach
                : Math.min(reach * reach, eye.distanceToSqr(vanillaHit.getLocation()));
        BlockPos block = vanillaHit.getType() == HitResult.Type.BLOCK
                ? ((BlockHitResult) vanillaHit).getBlockPos() : null;
        // A root lies at the minimum corner and can extend at most MAX_SIZE towards the ray.
        int minX = SectionPos.blockToSectionCoord(Math.min(eye.x, end.x) - AuctionDisplayBlockEntity.MAX_SIZE);
        int minZ = SectionPos.blockToSectionCoord(Math.min(eye.z, end.z) - AuctionDisplayBlockEntity.MAX_SIZE);
        int maxX = SectionPos.blockToSectionCoord(Math.max(eye.x, end.x));
        int maxZ = SectionPos.blockToSectionCoord(Math.max(eye.z, end.z));
        AuctionDisplayBlockEntity best = null;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                var roots = chunks.get(ChunkPos.asLong(x, z));
                if (roots == null) continue;
                for (var display : roots) {
                    if (display.isRemoved()) continue;
                    var box = display.bounds();
                    if (box.distanceToSqr(eye) > limit + 1.0E-6) continue;
                    // Inside a walk-through box, target the exit face so nearer blocks remain usable.
                    Vec3 hit = box.contains(eye) ? box.clip(end, eye).orElse(null) : box.clip(eye, end).orElse(null);
                    boolean hitRoot = display.getBlockPos().equals(block);
                    if (hit == null && !hitRoot) continue;
                    double distance = hit == null ? eye.distanceToSqr(vanillaHit.getLocation()) : eye.distanceToSqr(hit);
                    if (hitRoot) distance = Math.min(distance, eye.distanceToSqr(vanillaHit.getLocation()));
                    if (distance > limit + 1.0E-6) continue;
                    if (Math.abs(distance - limit) < 1.0E-6) {
                        if (best == null && !hitRoot && vanillaHit.getType() != HitResult.Type.MISS) continue;
                        if (best != null && display.getBlockPos().compareTo(best.getBlockPos()) >= 0) continue;
                    }
                    best = display;
                    limit = distance;
                }
            }
        }
        return best;
    }
}
