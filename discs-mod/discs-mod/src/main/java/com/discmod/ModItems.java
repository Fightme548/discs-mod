package com.discmod;

import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

public final class ModItems {
    public enum DiscType {
        WOOD("wood", 4f), STONE("stone", 5f), COPPER("copper", 5f), IRON("iron", 6f),
        GOLD("gold", 5f), DIAMOND("diamond", 8f), EMERALD("emerald", 7f),
        AMETHYST("amethyst", 6f), NETHERITE("netherite", 10f);
        public final String id;
        public final float damage;
        DiscType(String id, float damage) { this.id = id; this.damage = damage; }
    }

    public static final Map<DiscType, Item> DISCS = new EnumMap<>(DiscType.class);
    public static Item GOD;

    public static void init() {
        for (DiscType t : DiscType.values()) {
            DISCS.put(t, Registry.register(Registries.ITEM, new Identifier(DiscsMod.ID, t.id + "_disc"),
                    new DiscItem(new Item.Settings().maxCount(1), t.damage, false)));
        }
        GOD = Registry.register(Registries.ITEM, new Identifier(DiscsMod.ID, "god_disc"),
                new DiscItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC), 20f, true));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(e -> {
            DISCS.values().forEach(e::add);
            e.add(GOD);
        });
    }
}
