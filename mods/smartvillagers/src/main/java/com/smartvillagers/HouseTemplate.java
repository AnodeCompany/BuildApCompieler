package com.smartvillagers;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.List;

/** Дом 7x7 с двумя кроватями, дверью, окнами и крышей. Блоки ставятся по одному. */
public final class HouseTemplate {
    public record Entry(BlockPos rel, BlockState state) {}
    private static final List<Entry> BLOCKS = new ArrayList<>();

    static {
        BlockState air = Blocks.AIR.defaultBlockState();
        // расчистка
        for (int y = 1; y <= 5; y++) for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) add(x, y, z, air);
        // пол
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) add(x, 0, z, Blocks.COBBLESTONE.defaultBlockState());
        // стены
        for (int y = 1; y <= 3; y++)
            for (int x = 0; x < 7; x++)
                for (int z = 0; z < 7; z++) {
                    boolean edgeX = x == 0 || x == 6, edgeZ = z == 0 || z == 6;
                    if (!edgeX && !edgeZ) continue;
                    if (x == 3 && z == 0 && y <= 2) continue; // дверной проём
                    BlockState s = (edgeX && edgeZ) ? Blocks.OAK_LOG.defaultBlockState()
                            : (y == 2 && (x == 3 || z == 3)) ? Blocks.GLASS_PANE.defaultBlockState()
                            : Blocks.OAK_PLANKS.defaultBlockState();
                    add(x, y, z, s);
                }
        // крыша
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) add(x, 4, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int x = 1; x < 6; x++) for (int z = 1; z < 6; z++) add(x, 5, z, Blocks.SPRUCE_SLAB.defaultBlockState());
        // дверь
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        add(3, 1, 0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        add(3, 2, 0, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        // кровати (изголовье к северу)
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        add(1, 1, 4, bed.setValue(BedBlock.PART, BedPart.FOOT));
        add(1, 1, 5, bed.setValue(BedBlock.PART, BedPart.HEAD));
        BlockState bed2 = Blocks.BLUE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        add(5, 1, 4, bed2.setValue(BedBlock.PART, BedPart.FOOT));
        add(5, 1, 5, bed2.setValue(BedBlock.PART, BedPart.HEAD));
        // мебель и свет
        add(3, 1, 5, Blocks.CRAFTING_TABLE.defaultBlockState());
        add(3, 3, 5, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.NORTH));
        add(3, 3, 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
    }

    private static void add(int x, int y, int z, BlockState s) { BLOCKS.add(new Entry(new BlockPos(x, y, z), s)); }
    public static int size() { return BLOCKS.size(); }
    public static Entry get(int i) { return BLOCKS.get(i); }
}
