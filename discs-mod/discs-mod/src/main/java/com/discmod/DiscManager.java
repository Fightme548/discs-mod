package com.discmod;

import com.discmod.ModItems.DiscType;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleFactory;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleRegistry;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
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
    /** One natural altar per CELL x CELL chunks (7 chunks = 112 blocks). */
    private static final int CELL = 7;
    /** Minimum distance between two disc altars. */
    private static final int OVERWORLD_MIN_SEP = 700;
    private static final int NETHER_RADIUS = 600;       // nether blocks around the nether point above spawn
    private static final int NETHER_MIN_SEP = 350;
    /** These discs are hidden in the Nether, the rest in the Overworld. */
    private static final Set<DiscType> NETHER_DISCS =
            java.util.EnumSet.of(DiscType.GOLD, DiscType.EMERALD, DiscType.NETHERITE);
    /** Cells that have a loaded chunk but no altar decision yet. */
    private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();
    private static final Set<Long> PENDING_NETHER = ConcurrentHashMap.newKeySet();
    private static int ticks = 0;

    /** Which online player currently holds each disc (so a tie is settled the same way every tick). */
    private static final Map<DiscType, UUID> HOLDERS = new HashMap<>();
    /** Every currently loaded chunk, so containers inside them can be scanned. */
    private static final Set<WorldChunk> LOADED = ConcurrentHashMap.newKeySet();

    public static class State extends PersistentState {
        public boolean generated = false;
        public Set<String> placed = new java.util.HashSet<>();       // discs that already have an altar
        public Map<String, String> locations = new HashMap<>();      // disc id -> "x,y,z" of its barrel
        public Set<Long> cells = new java.util.HashSet<>();          // overworld altar cells already handled
        public Set<Long> netherCells = new java.util.HashSet<>();    // nether altar cells already handled
        public Map<String, String> spots = new HashMap<>();          // disc id -> "x,z,o|n" where its altar was built

        @Override
        public NbtCompound writeNbt(NbtCompound nbt) {
            nbt.putBoolean("generated", generated);
            NbtCompound loc = new NbtCompound();
            locations.forEach(loc::putString);
            nbt.put("locations", loc);
            NbtCompound pl = new NbtCompound();
            placed.forEach(k -> pl.putBoolean(k, true));
            nbt.put("placed", pl);
            nbt.putLongArray("cells", cells.stream().mapToLong(Long::longValue).toArray());
            nbt.putLongArray("netherCells", netherCells.stream().mapToLong(Long::longValue).toArray());
            NbtCompound sp = new NbtCompound();
            spots.forEach(sp::putString);
            nbt.put("spots", sp);
            return nbt;
        }

        public static State fromNbt(NbtCompound nbt) {
            State s = new State();
            s.generated = nbt.getBoolean("generated");
            NbtCompound loc = nbt.getCompound("locations");
            for (String k : loc.getKeys()) s.locations.put(k, loc.getString(k));
            for (String k : nbt.getCompound("placed").getKeys()) s.placed.add(k);
            for (long k : nbt.getLongArray("cells")) s.cells.add(k);
            for (long k : nbt.getLongArray("netherCells")) s.netherCells.add(k);
            NbtCompound sp = nbt.getCompound("spots");
            for (String k : sp.getKeys()) s.spots.put(k, sp.getString(k));
            return s;
        }
    }

    private static State state(MinecraftServer server) {
        return server.getOverworld().getPersistentStateManager()
                .getOrCreate(State::fromNbt, State::new, "discs_state");
    }

    public static void init() {
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            LOADED.add(chunk);
            long key = cellKey(Math.floorDiv(chunk.getPos().x, CELL), Math.floorDiv(chunk.getPos().z, CELL));
            if (world.getRegistryKey() == World.OVERWORLD) PENDING.add(key);
            else if (world.getRegistryKey() == World.NETHER) PENDING_NETHER.add(key);
        });
        ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> LOADED.remove(chunk));
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) ->
            dispatcher.register(CommandManager.literal("discaltar")
                .requires(src -> src.hasPermissionLevel(2))
                // /discaltar  -> a random undiscovered altar
                .executes(ctx -> {
                    State st = state(ctx.getSource().getServer());
                    if (st.locations.isEmpty()) {
                        ctx.getSource().sendFeedback(() -> Text.literal("No undiscovered disc altars."), false);
                        return 0;
                    }
                    List<String> ids = new ArrayList<>(st.locations.keySet());
                    String id = ids.get(ctx.getSource().getWorld().getRandom().nextInt(ids.size()));
                    String loc = st.locations.get(id);
                    ctx.getSource().sendFeedback(() -> Text.literal(
                            id + " disc altar: " + describe(loc)), false);
                    return 1;
                })
                // /discaltar <disc>  -> that disc's altar
                .then(CommandManager.argument("disc", StringArgumentType.word())
                    .suggests((ctx, builder) -> CommandSource.suggestMatching(
                            java.util.Arrays.stream(DiscType.values()).map(t -> t.id), builder))
                    .executes(ctx -> {
                        String id = StringArgumentType.getString(ctx, "disc").toLowerCase();
                        if (java.util.Arrays.stream(DiscType.values()).noneMatch(t -> t.id.equals(id))) {
                            ctx.getSource().sendError(Text.literal(
                                    "Unknown disc. Try wood, stone, copper, iron, gold, diamond, emerald, amethyst or netherite."));
                            return 0;
                        }
                        String loc = state(ctx.getSource().getServer()).locations.get(id);
                        if (loc == null) {
                            ctx.getSource().sendFeedback(() -> Text.literal(
                                    "The " + id + " disc has no undiscovered altar (already found, or not placed yet)."), false);
                            return 0;
                        }
                        ctx.getSource().sendFeedback(() -> Text.literal(
                                id + " disc altar: " + describe(loc)), false);
                        return 1;
                    }))));
        ServerTickEvents.END_SERVER_TICK.register(DiscManager::tick);
    }

    /** "x y z" plus the dimension if it is in the Nether. */
    private static String describe(String loc) {
        String[] a = loc.split(",");
        return a[0] + " " + a[1] + " " + a[2] + (a.length > 3 && a[3].equals("n") ? " (in the Nether)" : "");
    }

    /** Undiscovered disc altars (disc id -> "x,y,z"), used by the Disc Locator. */
    public static Map<String, String> altarLocations(MinecraftServer server) {
        return new HashMap<>(state(server).locations);
    }

    /** True while an online player holds this disc item (used to block crafting a second copy). */
    public static boolean isHeld(Item item) {
        for (Map.Entry<DiscType, Item> e : ModItems.DISCS.entrySet())
            if (e.getValue() == item) return HOLDERS.containsKey(e.getKey());
        return false;
    }

    private static void tick(MinecraftServer server) {
        ticks++;
        State st = state(server);
        if (ticks % 10 == 0) naturalStep(server.getOverworld(), st, PENDING, st.cells); // natural altars, one at a time
        if (ticks % 10 == 5) {
            ServerWorld nether = server.getWorld(World.NETHER);
            if (nether != null) naturalStep(nether, st, PENDING_NETHER, st.netherCells);
        }
        if (!server.getGameRules().getBoolean(UNIQUE_DISCS)) return;
        if (!st.generated && ticks >= 200 && ticks % 40 == 0) {
            generateStep(server, st); // one altar every 2 seconds so the server doesn't lag
        }
        // players every tick, loose/thrown discs every 5 ticks, containers every 20 ticks
        sweep(server, st, ticks % 5 == 0, ticks % 20 == 0);
    }

    // ---------- placement ----------

    private static long cellKey(int cellX, int cellZ) {
        return (((long) cellX) << 32) | (cellZ & 0xFFFFFFFFL);
    }

    /** Builds the altar for one pending cell: one altar somewhere inside every CELL x CELL chunk area. */
    private static void naturalStep(ServerWorld world, State st, Set<Long> pending, Set<Long> done) {
        Iterator<Long> it = pending.iterator();
        if (!it.hasNext()) return;
        long key = it.next();
        it.remove();
        if (done.contains(key)) return;
        done.add(key);
        st.markDirty();

        int cellX = (int) (key >> 32), cellZ = (int) key;
        Random cr = Random.create(world.getSeed() ^ (key * -7046029254386353131L));
        int span = CELL * 16;
        int cx = cellX * span + 8 + cr.nextInt(span - 16); // 8 blocks from the cell edge so altars never overlap
        int cz = cellZ * span + 8 + cr.nextInt(span - 16);
        Altar.build(world, cx, cz, null, world.getRandom()); // loot altar, no disc (skipped if there is no good ground)
    }

    /** The nine altars that hold a disc each: some in the Overworld, some in the Nether, spread far apart. */
    private static void generateStep(MinecraftServer server, State st) {
        ServerWorld overworld = server.getOverworld();
        BlockPos spawn = overworld.getSpawnPos();
        Random r = overworld.getRandom();
        for (DiscType t : DiscType.values()) {
            if (st.placed.contains(t.id)) continue;

            ServerWorld world = overworld;
            boolean nether = false;
            if (NETHER_DISCS.contains(t)) {
                ServerWorld n = server.getWorld(World.NETHER);
                if (n != null) { world = n; nether = true; }
            }
            int centreX = nether ? spawn.getX() / 8 : spawn.getX();
            int centreZ = nether ? spawn.getZ() / 8 : spawn.getZ();
            int radius = nether ? NETHER_RADIUS : RADIUS_BLOCKS;
            int sep = nether ? NETHER_MIN_SEP : OVERWORLD_MIN_SEP;

            List<int[]> existing = new ArrayList<>();
            for (String v : st.spots.values()) {
                String[] p = v.split(",");
                if (p[2].equals("n") == nether) existing.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])});
            }

            int[] spot = Altar.pickDiscSpot(world, centreX, centreZ, r, radius, sep, existing);
            BlockPos barrel = Altar.build(world, spot[0], spot[1], ModItems.DISCS.get(t), r);
            if (barrel == null) return; // no good ground there: try again next step

            (nether ? st.netherCells : st.cells).add(
                    cellKey(Math.floorDiv(spot[0] >> 4, CELL), Math.floorDiv(spot[1] >> 4, CELL)));
            st.spots.put(t.id, spot[0] + "," + spot[1] + "," + (nether ? "n" : "o"));
            st.locations.put(t.id, barrel.getX() + "," + barrel.getY() + "," + barrel.getZ() + (nether ? ",n" : ""));
            st.placed.add(t.id);
            st.markDirty();
            return;
        }
        st.generated = true; // every disc has its altar
        st.markDirty();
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
        boolean nether = a.length > 3 && a[3].equals("n");
        ServerWorld w = nether ? server.getWorld(World.NETHER) : server.getOverworld();
        if (w == null || !w.isChunkLoaded(pos)) return; // try again later when the chunk is loaded
        if (w.getBlockEntity(pos) instanceof Inventory inv) strip(inv, item, false);
        st.locations.remove(t.id);
        st.markDirty();
    }
}
