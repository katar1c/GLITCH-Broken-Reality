package dev.glitch;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class CursedGroveWood {
    private CursedGroveWood() {}
    public static final Block BLACK_ROOT_LOG = register("black_root_log", new RotatedPillarBlock(BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD)));
    public static final Block BLACK_ROOT_LEAVES = register("black_root_leaves", new LeavesBlock(BlockBehaviour.Properties.of().strength(0.2F).randomTicks().noOcclusion().sound(SoundType.GRASS)));
    public static final Block BLACK_ROOT_PLANKS = register("black_root_planks", new Block(BlockBehaviour.Properties.of().strength(2.0F, 3.0F).sound(SoundType.WOOD)));
    private static Block register(String name, Block block) {
        Identifier id = Identifier.fromNamespaceAndPath("glitch", name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id))));
        return block;
    }
    public static void initialize() {}
}
