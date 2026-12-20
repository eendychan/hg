package xah0b.hungergames;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Всё, что связано с поиском поверхности, равнин и постановкой сундуков. */
final class Terrain {
    private Terrain() {}

    /** Радиус поиска равнины вокруг координат 0,0. */
    static final int SEARCH_RADIUS = 2500;

    static boolean airLike(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!s.getFluidState().isEmpty()) return false;
        if (s.isAir()) return true;
        return s.canBeReplaced() && !s.is(BlockTags.FIRE) && s.getCollisionShape(level, p).isEmpty();
    }

    /** Можно ли на этот блок что-то поставить / встать. */
    static boolean solidGround(ServerLevel level, BlockPos below) {
        BlockState s = level.getBlockState(below);
        if (!s.getFluidState().isEmpty()) return false;
        if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.CACTUS)
                || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE)
                || s.is(Blocks.POWDER_SNOW)) {
            return false;
        }
        return s.isFaceSturdy(level, below, Direction.UP);
    }

    /** Свободное место (2 блока воздуха) на твёрдой земле. */
    static boolean spotOk(ServerLevel level, BlockPos p) {
        return airLike(level, p) && airLike(level, p.above()) && solidGround(level, p.below());
    }

    /** Первая свободная точка над поверхностью (листва не считается). */
    static BlockPos surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4); // гарантированно загружаем/генерируем чанк
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    static BlockPos chestSpotSurface(ServerLevel level, int x, int z) {
        BlockPos p = surface(level, x, z);
        return spotOk(level, p) ? p : null;
    }

    /** Для своей карты: ищем любые подходящие блоки в колонке вокруг высоты refY. */
    static BlockPos chestSpotScan(ServerLevel level, int x, int z, int refY, Random rng, boolean nearest) {
        level.getChunk(x >> 4, z >> 4);
        List<BlockPos> list = new ArrayList<>();
        for (int y = refY + 32; y >= refY - 24; y--) {
            BlockPos p = new BlockPos(x, y, z);
            if (spotOk(level, p)) list.add(p);
        }
        if (list.isEmpty()) return null;
        if (nearest) {
            BlockPos best = list.get(0);
            for (BlockPos q : list) {
                if (Math.abs(q.getY() - refY) < Math.abs(best.getY() - refY)) best = q;
            }
            return best;
        }
        return list.get(rng.nextInt(list.size()));
    }

    static ChestBlockEntity placeChest(ServerLevel level, BlockPos p, Random rng) {
        BlockState st = Blocks.CHEST.defaultBlockState()
                .setValue(ChestBlock.FACING, Direction.from2DDataValue(rng.nextInt(4)));
        level.setBlock(p, st, 3);
        BlockEntity be = level.getBlockEntity(p);
        return be instanceof ChestBlockEntity c ? c : null;
    }

    /** Точка, где можно встать, рядом с base (в пределах radius). */
    static BlockPos standNear(ServerLevel level, BlockPos base, int radius, Random rng) {
        int[] order = {0, 1, -1, 2, -2, 3, -3};
        for (int i = 0; i < 120; i++) {
            int r = radius + i / 40;
            int dx = rng.nextInt(r * 2 + 1) - r;
            int dz = rng.nextInt(r * 2 + 1) - r;
            if (dx == 0 && dz == 0) continue;
            int x = base.getX() + dx;
            int z = base.getZ() + dz;
            level.getChunk(x >> 4, z >> 4);
            for (int dy : order) {
                BlockPos p = new BlockPos(x, base.getY() + dy, z);
                if (spotOk(level, p)) return p;
            }
        }
        return base.above();
    }

    private static boolean plainsAt(ServerLevel level, int x, int z) {
        Holder<Biome> b = level.getBiome(new BlockPos(x, 72, z));
        return b.is(Biomes.PLAINS) || b.is(Biomes.SUNFLOWER_PLAINS);
    }

    /** Ищет ровную сухую равнину, возвращает точку на поверхности. */
    static BlockPos findPlains(ServerLevel level, Random rng) {
        for (int i = 0; i < 1500; i++) {
            int x = rng.nextInt(SEARCH_RADIUS * 2 + 1) - SEARCH_RADIUS;
            int z = rng.nextInt(SEARCH_RADIUS * 2 + 1) - SEARCH_RADIUS;
            if (!plainsAt(level, x, z)) continue;
            if (!plainsAt(level, x + 40, z) || !plainsAt(level, x - 40, z)
                    || !plainsAt(level, x, z + 40) || !plainsAt(level, x, z - 40)) continue;

            BlockPos s = surface(level, x, z);
            if (!spotOk(level, s)) continue;

            int good = 0;
            for (int k = 0; k < 16; k++) {
                double a = k * Math.PI / 8.0;
                int px = x + (int) Math.round(Math.cos(a) * 14);
                int pz = z + (int) Math.round(Math.sin(a) * 14);
                BlockPos q = surface(level, px, pz);
                if (solidGround(level, q.below()) && Math.abs(q.getY() - s.getY()) <= 4) good++;
            }
            if (good >= 13) return s;
        }
        return null;
    }
}
