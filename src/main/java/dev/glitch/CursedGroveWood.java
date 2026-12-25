package dev.glitch;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class CursedGroveWood {
    private CursedGroveWood() {}

    @FunctionalInterface
    private interface BlockFactory {
        Block create(BlockBehaviour.Properties properties);
    }

    public static final Block BLACK_ROOT_LOG = register("black_root_log",
        p -> new RotatedPillarBlock(p.strength(2.0F).sound(SoundType.WOOD)));
    public static final Block BLACK_ROOT_LEAVES = register("black_root_leaves",
        p -> new LeavesBlock(AmbientLeavesBlockSoundPlayer.noAmbientSound(), p.strength(0.2F).randomTicks().noOcclusion().sound(SoundType.GRASS)));
    public static final Block BLACK_ROOT_PLANKS = register("black_root_planks",
        p -> new Block(p.strength(2.0F, 3.0F).sound(SoundType.WOOD)));

    private static Block register(String name, BlockFactory factory) {
        Identifier id = Identifier.fromNamespaceAndPath("glitch", name);
        Block block = factory.create(BlockBehaviour.Properties.of()
            .setId(ResourceKey.create(Registries.BLOCK, id)));
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id,
            new BlockItem(block, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, id))));
        return block;
    }

    // Add the custom wood set to the vanilla Building Blocks creative tab.
    public static void initialize() {
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
            entries.accept(BLACK_ROOT_LOG);
            entries.accept(BLACK_ROOT_LEAVES);
            entries.accept(BLACK_ROOT_PLANKS);
        });
    }
}
