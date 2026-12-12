package com.discmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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

/** The magic altar: a stone platform with 5 to 8 barrels of end-city loot placed anywhere on it. */
public final class Altar {
    /** Chance for each barrel to also hold 1-2 netherite ingots. */
    private static final float NETHERITE_CHANCE = 0.15f;

    /** Ground height at this spot, or Integer.MIN_VALUE if it is water. */
    public static int groundY(ServerWorld w, int x, int z) {
        w.getChunk(new BlockPos(x, 64, z));
        int y = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        return w.getBlockState(new BlockPos(x, y - 1, z)).getFluidState().isEmpty() ? y : Integer.MIN_VALUE;
    }

    /** Picks a random spot 200 to (radius-50) blocks from spawn, preferring dry land. Returns {x, z}. */
    public static int[] pickDiscSpot(ServerWorld w, BlockPos spawn, Random r, int radius) {
        int x = spawn.getX(), z = spawn.getZ();
        for (int attempt = 0; attempt < 20; attempt++) {
            double a = r.nextDouble() * Math.PI * 2;
            double dist = 200 + r.nextDouble() * (radius - 250);
            x = spawn.getX() + (int) (Math.cos(a) * dist);
            z = spawn.getZ() + (int) (Math.sin(a) * dist);
            if (groundY(w, x, z) != Integer.MIN_VALUE) break;
        }
        return new int[]{x, z};
    }

    /**
     * Builds an altar centred on (cx, cz). If disc is not null, one random barrel also holds that disc
     * and its position is returned. Returns null if there is no disc or the spot was water (nothing built).
     */
    public static BlockPos build(ServerWorld w, int cx, int cz, Item disc, Random r) {
        int y = groundY(w, cx, cz);
        if (y == Integer.MIN_VALUE) return null;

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

        // every free block on the platform is a possible barrel spot
        List<int[]> spots = new ArrayList<>();
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                boolean centre = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                boolean pillar = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                if (!centre && !pillar) spots.add(new int[]{dx, dz});
            }
        Collections.shuffle(spots, new java.util.Random(r.nextLong()));

        int count = 5 + r.nextInt(4); // 5 to 8 barrels
        int discIndex = r.nextInt(count);
        BlockPos discBarrel = null;
        for (int i = 0; i < count; i++) {
            BlockPos pos = new BlockPos(cx + spots.get(i)[0], y, cz + spots.get(i)[1]);
            w.setBlockState(pos, Blocks.BARREL.getDefaultState().with(BarrelBlock.FACING, Direction.UP));
            LootableContainerBlockEntity.setLootTable(w, r, pos, LootTables.END_CITY_TREASURE_CHEST);
            if (w.getBlockEntity(pos) instanceof LootableContainerBlockEntity be) {
                be.checkLootInteraction(null); // roll the loot now so the extras can be added
                if (r.nextFloat() < NETHERITE_CHANCE) insert(be, new ItemStack(Items.NETHERITE_INGOT, 1 + r.nextInt(2)), r);
                if (disc != null && i == discIndex) {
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
