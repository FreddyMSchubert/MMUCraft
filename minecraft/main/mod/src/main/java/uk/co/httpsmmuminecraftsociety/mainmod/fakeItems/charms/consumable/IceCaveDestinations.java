package uk.co.httpsmmuminecraftsociety.mainmod.fakeItems.charms.consumable;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.NoiseBiomeResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import uk.co.httpsmmuminecraftsociety.mainmod.utils.TeleportPotionUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

final class IceCaveDestinations {
    private static final int RADIUS = 15_000;
    private static final int CAVE_SPACING = 768;
    private static final int POOL_SIZE = 3;
    private static final int SEARCH_INTERVAL = 5;
    private static final int COLUMNS_PER_SEARCH = 4;
    private static final int CHUNK_REQUEST_INTERVAL = 20;
    private static final int LOAD_TIMEOUT = 20 * 60;
    private static final TicketType SEARCH_TICKET = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
    private static final Identifier STORAGE_ID = Identifier.fromNamespaceAndPath("mainmod", "frostseeking_pool");
    private static final Codec<List<BlockPos>> POSITIONS = BlockPos.CODEC.listOf();

    private final ServerLevel level;
    private final NoiseBiomeResolver biomes;
    private final int searchTop;
    private final List<BlockPos> ready = new ArrayList<>();
    private final Deque<BlockPos> restore = new ArrayDeque<>();
    private BlockPos lastUsed;
    private PendingChunk pending;
    private long nextSearch;

    IceCaveDestinations(ServerLevel level) {
        this.level = level;
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        var source = generator.getBiomeSource();
        biomes = source.possibleBiomes().stream().anyMatch(biome -> biome.is(Biomes.ICE_CAVES))
                ? source.createUncachedResolver(chunks.randomState()) : null;
        searchTop = generator.getSeaLevel();

        CompoundTag saved = level.getServer().getCommandStorage().get(STORAGE_ID);
        saved.read("ready", POSITIONS).orElse(List.of()).stream().limit(POOL_SIZE).forEach(restore::addLast);
        lastUsed = saved.read("lastUsed", BlockPos.CODEC).orElse(null);
    }

    void tick() {
        long time = level.getGameTime();
        if (time % SEARCH_INTERVAL != 0) return;

        if (ready.removeIf(cave -> {
            if (withinSearchArea(cave)) return false;
            release(chunkAt(cave));
            return true;
        })) save();

        if (pending != null) {
            if (!pending.loading().isDone() && time - pending.startedAt() < LOAD_TIMEOUT) return;
            finishLoading();
        }
        if (ready.size() >= POOL_SIZE || time < nextSearch) return;

        BlockPos candidate = restore.pollFirst();
        boolean restoring = candidate != null;
        if (!restoring) candidate = findCandidate();
        if (candidate == null) return;
        if (!withinSearchArea(candidate) || nearKnownCave(candidate)) {
            if (restoring) save();
            return;
        }

        ChunkPos chunk = chunkAt(candidate);
        nextSearch = time + CHUNK_REQUEST_INTERVAL;
        try {
            var loading = level.getChunkSource().addTicketAndLoadWithRadius(SEARCH_TICKET, chunk, 0);
            pending = new PendingChunk(chunk, loading, time, candidate, restoring);
        } catch (RuntimeException exception) {
            release(chunk);
            if (restoring) save();
        }
    }

    private BlockPos findCandidate() {
        if (biomes == null) return null;
        BlockPos spawn = level.getRespawnData().globalPos().pos();
        for (int attempt = 0; attempt < COLUMNS_PER_SEARCH; attempt++) {
            int x = spawn.getX() + level.getRandom().nextInt(2 * RADIUS + 1) - RADIUS;
            int z = spawn.getZ() + level.getRandom().nextInt(2 * RADIUS + 1) - RADIUS;
            // Probe a column inside the chunk so biome verification can stay within that chunk.
            BlockPos column = new BlockPos((x & ~15) + 8, 0, (z & ~15) + 8);
            if (!withinSearchArea(column) || nearKnownCave(column)) continue;
            for (int y = level.getMinY(); y <= searchTop; y += 8) {
                if (biomes.getNoiseBiome(column.getX() >> 2, y >> 2, column.getZ() >> 2).is(Biomes.ICE_CAVES)) {
                    return column;
                }
            }
        }
        return null;
    }

    private void finishLoading() {
        PendingChunk request = pending;
        pending = null;
        LevelChunk chunk = level.getChunkSource().getChunkNow(request.chunk().x(), request.chunk().z());
        BlockPos cave = chunk == null ? null : findCaveColumn(chunk);
        if (cave == null) release(request.chunk());
        else ready.add(cave);
        if (request.restoring() || cave != null) save();
    }

    private BlockPos findCaveColumn(LevelChunk chunk) {
        if (chunk.collectBiomesInPalette(new HashSet<>()).stream().noneMatch(biome -> biome.is(Biomes.ICE_CAVES))) {
            return null;
        }
        // Interior columns keep the biome manager's interpolation within the loaded chunk.
        int startX = chunk.getPos().x() << 4;
        int startZ = chunk.getPos().z() << 4;
        for (int x = startX + 3; x <= startX + 13; x += 2) {
            for (int z = startZ + 3; z <= startZ + 13; z += 2) {
                BlockPos surface = safeSurface(chunk, x, z);
                if (surface == null || !withinSearchArea(surface) || nearKnownCave(surface)) continue;
                for (int y = Math.min(searchTop, surface.getY() - 2); y >= level.getMinY(); y -= 4) {
                    BlockPos cave = new BlockPos(x, y, z);
                    if (level.getBiome(cave).is(Biomes.ICE_CAVES)) return cave;
                }
            }
        }
        return null;
    }

    boolean teleport(ServerPlayer player) {
        BlockPos last = player.getAttached(PotionOfFrostseekingCharm.LAST_CAVE);
        Iterator<BlockPos> entries = ready.iterator();
        while (entries.hasNext()) {
            BlockPos cave = entries.next();
            if (last != null && horizontalDistanceSquared(cave, last) < (long) CAVE_SPACING * CAVE_SPACING) continue;

            ChunkPos chunkPos = chunkAt(cave);
            LevelChunk chunk = level.getChunkSource().getChunkNow(chunkPos.x(), chunkPos.z());
            BlockPos surface = chunk == null ? null : safeSurface(chunk, cave.getX(), cave.getZ());
            entries.remove();
            try {
                if (surface == null || surface.getY() <= cave.getY() || !withinSearchArea(surface)
                        || !level.getBiome(cave).is(Biomes.ICE_CAVES)) continue;
                if (!TeleportPotionUtils.teleportWithCompanions("frostseeking", player, level,
                        surface.getX() + 0.5, surface.getY(), surface.getZ() + 0.5, player.getYRot(), player.getXRot())) {
                    return false;
                }
                player.setAttached(PotionOfFrostseekingCharm.LAST_CAVE, cave);
                lastUsed = cave;
                return true;
            } finally {
                release(chunkPos);
                save();
            }
        }
        return false;
    }

    private BlockPos safeSurface(LevelChunk chunk, int x, int z) {
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        if (y <= level.getMinY() || y + 2 >= level.getMaxY()) return null;
        BlockPos floor = new BlockPos(x, y, z);
        BlockState ground = chunk.getBlockState(floor);
        BlockPos feet = floor.above();
        if (!ground.getFluidState().isEmpty() || !ground.isFaceSturdy(level, floor, Direction.UP)
                || ground.is(BlockTags.LEAVES) || ground.is(BlockTags.CAMPFIRES) || ground.is(Blocks.MAGMA_BLOCK)
                || ground.is(Blocks.POWDER_SNOW) || ground.is(Blocks.CACTUS)
                || !chunk.getBlockState(feet).isAir() || !chunk.getBlockState(feet.above()).isAir()) return null;
        return feet;
    }

    private boolean withinSearchArea(BlockPos pos) {
        BlockPos spawn = level.getRespawnData().globalPos().pos();
        return horizontalDistanceSquared(pos, spawn) <= (long) RADIUS * RADIUS
                && level.getWorldBorder().isWithinBounds(pos.getX() + 0.5, pos.getZ() + 0.5);
    }

    private boolean nearKnownCave(BlockPos pos) {
        long spacingSquared = (long) CAVE_SPACING * CAVE_SPACING;
        // Twice the player's exclusion radius lets their previous cave rule out at most one ready landing.
        return ready.stream().anyMatch(cave -> horizontalDistanceSquared(pos, cave) < 4 * spacingSquared)
                || (lastUsed != null && horizontalDistanceSquared(pos, lastUsed) < spacingSquared);
    }

    private static long horizontalDistanceSquared(BlockPos first, BlockPos second) {
        long dx = (long) first.getX() - second.getX();
        long dz = (long) first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }

    private void save() {
        List<BlockPos> saved = new ArrayList<>(ready);
        saved.addAll(restore);
        if (pending != null && pending.restoring()) saved.add(pending.candidate());
        CompoundTag data = new CompoundTag();
        data.store("ready", POSITIONS, saved);
        if (lastUsed != null) data.store("lastUsed", BlockPos.CODEC, lastUsed);
        level.getServer().getCommandStorage().set(STORAGE_ID, data);
    }

    void close() {
        for (BlockPos cave : ready) release(chunkAt(cave));
        if (pending != null) release(pending.chunk());
    }

    private void release(ChunkPos chunk) {
        level.getChunkSource().removeTicketWithRadius(SEARCH_TICKET, chunk, 0);
    }

    private static ChunkPos chunkAt(BlockPos pos) {
        return new ChunkPos(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private record PendingChunk(ChunkPos chunk, CompletableFuture<?> loading, long startedAt, BlockPos candidate,
                                boolean restoring) {}
}
