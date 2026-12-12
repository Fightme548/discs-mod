package com.discmod;

import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.LootableContainerBlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTables;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;

/** The magic altar: a stone platform with 6 barrels of end-city loot, one of which holds a disc. */
public final class Altar {
    // Barrel positions relative to the centre of the altar (6 barrels).
    private static final int[][] BARRELS = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 2}, {-2, -2}};

    /** Builds an altar somewhere in the radius and returns the position of the barrel holding the disc. */
    public static BlockPos build(ServerWorld w, BlockPos spawn, Random r, Item disc, int radius) {
        int cx = spawn.getX(), cz = spawn.getZ(), y = 64;
        for (int attempt = 0; attempt < 20; attempt++) {
            double a = r.nextDouble() * Math.PI * 2;
            double dist = 200 + r.nextDouble() * (radius - 250);
            cx = spawn.getX() + (int) (Math.cos(a) * dist);
            cz = spawn.getZ() + (int) (Math.sin(a) * dist);
            w.getChunk(new BlockPos(cx, 64, cz));
            y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, cx, cz);
            if (w.getBlockState(new BlockPos(cx, y - 1, cz)).getFluidState().isEmpty()) break; // not in water
        }
        // make sure the whole footprint is generated
        for (int dx = -4; dx <= 4; dx += 4)
            for (int dz = -4; dz <= 4; dz += 4) w.getChunk(new BlockPos(cx + dx, 64, cz + dz));

        // clear the space and build the platform
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                for (int dy = 0; dy <= 5; dy++) set(w, cx + dx, y + dy, cz + dz, Blocks.AIR);
                for (int dy = -4; dy <= -2; dy++) set(w, cx + dx, y + dy, cz + dz, Blocks.STONE_BRICKS);
                boolean centre = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                Block top;
                if (centre) top = Blocks.CRYING_OBSIDIAN;
                else if (Math.max(Math.abs(dx), Math.abs(dz)) == 4) top = Blocks.POLISHED_BLACKSTONE_BRICKS;
                else {
                    int n = r.nextInt(6);
                    top = n == 0 ? Blocks.CRACKED_STONE_BRICKS : n == 1 ? Blocks.MOSSY_STONE_BRICKS : Blocks.STONE_BRICKS;
                }
                set(w, cx + dx, y - 1, cz + dz, top);
            }
        }

        // the altar itself, four lit pillars and some amethyst
        set(w, cx, y, cz, Blocks.ENCHANTING_TABLE);
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                for (int dy = 0; dy <= 2; dy++) set(w, cx + 3 * sx, y + dy, cz + 3 * sz, Blocks.CHISELED_STONE_BRICKS);
                set(w, cx + 3 * sx, y + 3, cz + 3 * sz, Blocks.SOUL_LANTERN);
                set(w, cx + sx, y, cz + sz, Blocks.AMETHYST_CLUSTER);
            }

        // the barrels: every one gets end-city loot, a few get netherite, one holds the disc
        int discIndex = r.nextInt(BARRELS.length);
        BlockPos discBarrel = null;
        for (int i = 0; i < BARRELS.length; i++) {
            BlockPos pos = new BlockPos(cx + BARRELS[i][0], y, cz + BARRELS[i][1]);
            w.setBlockState(pos, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
            LootableContainerBlockEntity.setLootTable(w, r, pos, LootTables.END_CITY_TREASURE_CHEST);
            if (w.getBlockEntity(pos) instanceof LootableContainerBlockEntity be) {
                be.checkLootInteraction(null); // roll the loot now so the extras can be added
                if (r.nextFloat() < 0.35f) insert(be, new ItemStack(Items.NETHERITE_INGOT, 1 + r.nextInt(2)), r);
                if (i == discIndex) {
                    insert(be, new ItemStack(disc), r);
                    discBarrel = pos;
                }
            }
        }
        return discBarrel;
    }

    private static void set(ServerWorld w, int x, int y, int z, Block b) {
        w.setBlockState(new BlockPos(x, y, z), b.getDefaultState());
    }

    private static void insert(Inventory inv, ItemStack s, Random r) {
        for (int tries = 0; tries < 40; tries++) {
            int slot = r.nextInt(inv.size());
            if (inv.getStack(slot).isEmpty()) { inv.setStack(slot, s); return; }
        }
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isEmpty()) { inv.setStack(i, s); return; }
        }
        inv.setStack(0, s);
    }
}
