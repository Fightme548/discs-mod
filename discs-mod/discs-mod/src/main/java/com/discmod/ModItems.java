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
        WOOD("wood", 4f, 3), STONE("stone", 5f, 5), COPPER("copper", 5f, 7), IRON("iron", 6f, 9),
        GOLD("gold", 5f, 11), DIAMOND("diamond", 8f, 14), EMERALD("emerald", 7f, 17),
        AMETHYST("amethyst", 6f, 20), NETHERITE("netherite", 10f, 24);
        public final String id;
        public final float damage;
        public final int bounces;
        DiscType(String id, float damage, int bounces) { this.id = id; this.damage = damage; this.bounces = bounces; }
    }

    public static final Map<DiscType, Item> DISCS = new EnumMap<>(DiscType.class);
    public static Item GOD;
    public static Item LOCATOR;

    public static void init() {
        for (DiscType t : DiscType.values()) {
            DISCS.put(t, Registry.register(Registries.ITEM, new Identifier(DiscsMod.ID, t.id + "_disc"),
                    new DiscItem(new Item.Settings().maxCount(1), t.damage, t.bounces, false)));
        }
        GOD = Registry.register(Registries.ITEM, new Identifier(DiscsMod.ID, "god_disc"),
                new DiscItem(new Item.Settings().maxCount(1).rarity(Rarity.EPIC), 20f, 30, true));
        LOCATOR = Registry.register(Registries.ITEM, new Identifier(DiscsMod.ID, "disc_locator"),
                new DiscLocatorItem(new Item.Settings().maxCount(1).rarity(Rarity.UNCOMMON)));
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(e -> {
            DISCS.values().forEach(e::add);
            e.add(GOD);
            e.add(LOCATOR);
        });
    }
}
