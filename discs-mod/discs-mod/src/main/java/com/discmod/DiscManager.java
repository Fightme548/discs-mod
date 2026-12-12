package com.discmod;

import com.discmod.ModItems.DiscType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.StructureTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.Heightmap;
import net.minecraft.world.PersistentState;
import net.minecraft.world.chunk.WorldChunk;

/**
 * The uniqueDiscs game rule: the moment a disc is in a player's inventory, every other copy of it
 * (other players, ground, thrown, chests in loaded chunks, the structure chest) is deleted.
 */
public final class DiscManager {
    /** /gamerule uniqueDiscs true|false (default true) */
    public static final GameRules.Key<GameRules.BooleanRule> UNIQUE_DISCS =
            GameRuleRegistry.register("uniqueDiscs", GameRules.Category.MISC, GameRuleFactory.createBooleanRule(true));

    private static final int RADIUS_BLOCKS = 100 * 16; // 100 chunks
    private static int ticks = 0;

    /** Which online player currently holds each disc (so a tie is settled the same way every tick). */
    private static final Map<DiscType, UUID> HOLDERS = new HashMap<>();
    /** Every currently loaded chunk, so containers inside them can be scanned. */
    private static final Set<WorldChunk> LOADED = ConcurrentHashMap.newKeySet();

    public static class State extends PersistentState {
        public boolean generated = false;
        public Map<String, String> locations = new HashMap<>(); // disc id -> "x,y,z"

        @Override
        public NbtCompound writeNbt(NbtCompound nbt) {
            nbt.putBoolean("generated", generated);
            NbtCompound loc = new NbtCompound();
            locations.forEach(loc::putString);
            nbt.put("locations", loc);
            return nbt;
        }

        public static State fromNbt(NbtCompound nbt) {
            State s = new State();
            s.generated = nbt.getBoolean("generated");
            NbtCompound loc = nbt.getCompound("locations");
            for (String k : loc.getKeys()) s.locations.put(k, loc.getString(k));
            return s;
        }
    }

    private static State state(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(State::fromNbt, State::new, "discs_state");
    }

    public static void init() {
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> LOADED.add(chunk));
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> LOADED.remove(chunk));
        ServerTickEvents.END_SERVER_TICK.register(DiscManager::tick);
    }
    /** True while an online player holds this disc item (used to block crafting a second copy). */
    public static boolean isHeld(Item item) {
        for (Map.Entry<DiscType, Item> e : ModItems.DISCS.entrySet())
            if (e.getValue() == item) return HOLDERS.containsKey(e.getKey());
        return false;
    }
    private static void tick(MinecraftServer server) {
        ticks++;
        if (!server.getGameRules().getBoolean(UNIQUE_DISCS)) return;
        State st = state(server);
        if (!st.generated && ticks >= 200 && ticks % 40 == 0) {
            generate(server.getOverworld(), st);
            st.generated = true;
            st.markDirty();
        }
        // players every tick, loose/thrown discs every 5 ticks, containers every 20 ticks
        sweep(server, st, ticks % 5 == 0, ticks % 20 == 0);
    }

    // ---------- placement ----------

    private static void generate(ServerWorld world, State st) {
        BlockPos spawn = world.getSpawnPos();
        Random r = world.getRandom();
        int idx = 0;
        for (DiscType t : DiscType.values()) {
            BlockPos from = spawn.add(r.nextInt(1601) - 800, 0, r.nextInt(1601) - 800);
            BlockPos hit = world.locateStructure(StructureTags.VILLAGE, from, 50, false);
            BlockPos at;
            if (hit != null && Math.abs(hit.getX() - spawn.getX()) <= RADIUS_BLOCKS
                    && Math.abs(hit.getZ() - spawn.getZ()) <= RADIUS_BLOCKS) {
                at = hit.add(idx, 0, 0);
            } else {
                at = buildShrine(world, spawn, r); // no structure in range: make one at the edge
            }
            BlockPos chest = putInChest(world, at, ModItems.DISCS.get(t));
            st.locations.put(t.id, chest.getX() + "," + chest.getY() + "," + chest.getZ());
            idx++;
        }
    }

    private static BlockPos buildShrine(ServerWorld world, BlockPos spawn, Random r) {
        double a = r.nextDouble() * Math.PI * 2;
        int x = spawn.getX() + (int) (Math.cos(a) * (RADIUS_BLOCKS - 20));
        int z = spawn.getZ() + (int) (Math.sin(a) * (RADIUS_BLOCKS - 20));
        world.getChunk(new BlockPos(x, 64, z));
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                world.setBlockState(new BlockPos(x + dx, y - 1, z + dz), Blocks.STONE_BRICKS.getDefaultState());
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2)
                    for (int h = 0; h < 3; h++)
                        world.setBlockState(new BlockPos(x + dx, y + h, z + dz), Blocks.STONE_BRICKS.getDefaultState());
            }
        return new BlockPos(x, y, z);
    }

    private static BlockPos putInChest(ServerWorld world, BlockPos p, Item item) {
        world.getChunk(p);
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, p.getX(), p.getZ());
        BlockPos pos = new BlockPos(p.getX(), y, p.getZ());
        world.setBlockState(pos, Blocks.CHEST.getDefaultState());
        if (world.getBlockEntity(pos) instanceof ChestBlockEntity c) c.setStack(13, new ItemStack(item));
        return pos;
    }

    // ---------- one-of-each enforcement ----------

    private static void sweep(MinecraftServer server, State st, boolean entityPass, boolean containerPass) {
        List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();

        for (DiscType t : DiscType.values()) {
            Item item = ModItems.DISCS.get(t);

            // 1. Who holds it? Keep the recorded holder if they still have it, else the first player who does.
            ServerPlayerEntity keeper = null;
            UUID recorded = HOLDERS.get(t);
            for (ServerPlayerEntity p : players) {
                if (!holds(p, item)) continue;
                if (keeper == null) keeper = p;
                if (p.getUuid().equals(recorded)) { keeper = p; break; }
            }
            if (keeper == null) { HOLDERS.remove(t); continue; }
            HOLDERS.put(t, keeper.getUuid());

            // 2. Delete every copy held by other players, and extra copies held by the keeper.
            for (ServerPlayerEntity p : players) {
                boolean first = (p == keeper);
                first = strip(p.getInventory(), item, first);
                strip(p.getEnderChestInventory(), item, first && p == keeper ? true : false);
            }

            // 3. The structure chest copy goes as soon as the disc is found.
            removeFromChest(server, st, t, item);

            // 4. Loose and thrown copies.
            if (entityPass) {
                for (ServerWorld w : server.getWorlds()) {
                    for (Entity e : w.iterateEntities()) {
                        if (e instanceof ItemEntity ie && ie.getStack().isOf(item)) ie.discard();
                        else if (e instanceof DiscProjectile dp && dp.getStack().isOf(item)) dp.discard();
                    }
                }
            }

            // 5. Copies sitting in chests, barrels, hoppers... in loaded chunks.
            if (containerPass) {
                for (WorldChunk chunk : LOADED) {
                    for (BlockEntity be : new ArrayList<>(chunk.getBlockEntities().values())) {
                        if (be instanceof Inventory inv) strip(inv, item, false);
                    }
                }
            }
        }
    }

    private static boolean holds(ServerPlayerEntity p, Item item) {
        return count(p.getInventory(), item) > 0 || count(p.getEnderChestInventory(), item) > 0;
    }

    private static int count(Inventory inv, Item item) {
        int n = 0;
        for (int i = 0; i < inv.size(); i++) if (inv.getStack(i).isOf(item)) n++;
        return n;
    }

    /**
     * Removes copies from an inventory. If keepOne is true the first copy found is kept (and trimmed to 1).
     * Returns true if the keep slot is still available afterwards, false if a copy was kept here.
     */
    private static boolean strip(Inventory inv, Item item, boolean keepOne) {
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isOf(item)) continue;
            if (keepOne) {
                if (s.getCount() > 1) s.setCount(1);
                keepOne = false;
            } else {
                inv.setStack(i, ItemStack.EMPTY);
            }
        }
        return keepOne;
    }

    private static void removeFromChest(MinecraftServer server, State st, DiscType t, Item item) {
        String loc = st.locations.get(t.id);
        if (loc == null) return;
        String[] a = loc.split(",");
        BlockPos pos = new BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
        ServerWorld w = server.getOverworld();
        if (!w.isChunkLoaded(pos)) return; // try again later when the chunk is loaded
        if (w.getBlockEntity(pos) instanceof ChestBlockEntity c) strip(c, item, false);
        st.locations.remove(t.id);
        st.markDirty();
    }
}
