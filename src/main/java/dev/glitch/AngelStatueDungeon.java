package dev.glitch;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;

public final class AngelStatueDungeon {
    private static final long CHUNK_SPAWN_MODULUS = 900L;

    private AngelStatueDungeon() {}

    public static void initialize() {
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (!(level instanceof ServerLevel serverLevel) || serverLevel.dimension() != Level.OVERWORLD) {
                return;
            }

            int chunkX = chunk.getPos().getMinBlockX();
            int chunkZ = chunk.getPos().getMinBlockZ();
            long seed = mix(serverLevel.getSeed() ^ ((long) chunkX * 341873128712L)
                ^ ((long) chunkZ * 132897987541L));
            if (Math.floorMod(seed, CHUNK_SPAWN_MODULUS) != 0L) {
                return;
            }

            int x = chunkX + 8;
            int z = chunkZ + 8;
            int y = serverLevel.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
            if (y < serverLevel.getMinY() + 8 || y > serverLevel.getMaxY() - 16) {
                return;
            }

            // Keep the wings and pedestal on reasonably level ground.
            for (int dx : new int[] {-7, 7}) {
                for (int dz : new int[] {-3, 3}) {
                    int cornerY = serverLevel.getHeight(Heightmap.Types.WORLD_SURFACE, x + dx, z + dz);
                    if (Math.abs(cornerY - y) > 3) return;
                }
            }

            BlockPos chestPos = new BlockPos(x, y + 1, z + 3);
            // The pedestal remains as a marker so revisiting a chunk never refills the chest.
            if (serverLevel.getBlockState(new BlockPos(x, y, z + 3)).is(Blocks.CHISELED_STONE_BRICKS)) {
                return;
            }

            buildPedestal(serverLevel, x, y, z);
            buildAngel(serverLevel, x, y, z);

            serverLevel.setBlock(new BlockPos(x, y, z + 3), Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), 3);
            serverLevel.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
            BlockEntity blockEntity = serverLevel.getBlockEntity(chestPos);
            if (blockEntity instanceof Container container) {
                ItemStack crystal = new ItemStack(SoulGem.ITEM);
                crystal.set(DataComponents.CUSTOM_NAME, Component.literal("Кристалл способности"));
                container.setItem(13, crystal);
                container.setChanged();
            }
        });
    }

    private static void buildPedestal(ServerLevel level, int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                level.setBlock(new BlockPos(x + dx, y, z + dz),
                    Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 3);
                if (Math.abs(dx) == 3 || Math.abs(dz) == 3) {
                    level.setBlock(new BlockPos(x + dx, y + 1, z + dz),
                        Blocks.DEEPSLATE_BRICKS.defaultBlockState(), 3);
                }
            }
        }
        // Open the front approach to the altar chest.
        for (int dz = 1; dz <= 3; dz++) {
            level.setBlock(new BlockPos(x, y + 1, z + dz), Blocks.AIR.defaultBlockState(), 3);
        }
        level.setBlock(new BlockPos(x, y + 1, z + 3), Blocks.AIR.defaultBlockState(), 3);
    }

    private static void buildAngel(ServerLevel level, int x, int y, int z) {
        // Robed body and shoulders.
        for (int dy = 3; dy <= 8; dy++) {
            int halfWidth = dy <= 4 ? 2 : 1;
            for (int dx = -halfWidth; dx <= halfWidth; dx++) {
                level.setBlock(new BlockPos(x + dx, y + dy, z),
                    dy == 8 ? Blocks.QUARTZ_BLOCK.defaultBlockState()
                        : Blocks.CALCITE.defaultBlockState(), 3);
            }
        }

        // Head and a bright halo.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(new BlockPos(x + dx, y + 9, z + dz),
                    Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
            }
        }
        level.setBlock(new BlockPos(x, y + 10, z), Blocks.SEA_LANTERN.defaultBlockState(), 3);
        for (int dx = -2; dx <= 2; dx++) {
            level.setBlock(new BlockPos(x + dx, y + 11, z - 1),
                (Math.abs(dx) == 2 ? Blocks.QUARTZ_PILLAR : Blocks.QUARTZ_BLOCK).defaultBlockState(), 3);
        }
        level.setBlock(new BlockPos(x - 2, y + 10, z - 1), Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
        level.setBlock(new BlockPos(x + 2, y + 10, z - 1), Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);

        // Symmetrical swept wings, with a stepped feather silhouette.
        for (int i = 0; i <= 6; i++) {
            int wingX = 2 + i;
            int wingY = 8 - i / 2;
            for (int feather = 0; feather < 3; feather++) {
                int featherY = wingY - feather;
                level.setBlock(new BlockPos(x - wingX, y + featherY, z),
                    Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
                level.setBlock(new BlockPos(x + wingX, y + featherY, z),
                    Blocks.QUARTZ_BLOCK.defaultBlockState(), 3);
            }
            if (i < 5) {
                level.setBlock(new BlockPos(x - wingX, y + wingY + 1, z),
                    Blocks.CALCITE.defaultBlockState(), 3);
                level.setBlock(new BlockPos(x + wingX, y + wingY + 1, z),
                    Blocks.CALCITE.defaultBlockState(), 3);
            }
        }

        // Tall central plinth and subtle light at the angel's feet.
        level.setBlock(new BlockPos(x, y + 2, z), Blocks.CHISELED_DEEPSLATE.defaultBlockState(), 3);
        level.setBlock(new BlockPos(x, y + 3, z), Blocks.CALCITE.defaultBlockState(), 3);
        level.setBlock(new BlockPos(x, y + 1, z - 2), Blocks.SEA_LANTERN.defaultBlockState(), 3);
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
