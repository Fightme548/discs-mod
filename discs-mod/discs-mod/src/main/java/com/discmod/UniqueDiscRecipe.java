package com.discmod;

import com.google.gson.JsonObject;
import net.minecraft.inventory.RecipeInputInventory;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

/** A normal shaped recipe that stops matching while a player holds that disc. */
public class UniqueDiscRecipe extends ShapedRecipe {
    public UniqueDiscRecipe(ShapedRecipe r) {
        super(r.getId(), r.getGroup(), r.getCategory(), r.getWidth(), r.getHeight(),
                r.getIngredients(), r.getOutput(null));
    }

    @Override
    public boolean matches(RecipeInputInventory inv, World world) {
        if (!super.matches(inv, world)) return false;
        if (world instanceof ServerWorld sw
                && sw.getGameRules().getBoolean(DiscManager.UNIQUE_DISCS)
                && DiscManager.isHeld(getOutput(world.getRegistryManager()).getItem())) {
            return false; // someone already has this disc in their inventory
        }
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() { return ModRecipes.UNIQUE_DISC; }

    public static class Serializer implements RecipeSerializer<UniqueDiscRecipe> {
        @Override
        public UniqueDiscRecipe read(Identifier id, JsonObject json) {
            return new UniqueDiscRecipe(RecipeSerializer.SHAPED.read(id, json));
        }

        @Override
        public UniqueDiscRecipe read(Identifier id, PacketByteBuf buf) {
            return new UniqueDiscRecipe(RecipeSerializer.SHAPED.read(id, buf));
        }

        @Override
        public void write(PacketByteBuf buf, UniqueDiscRecipe recipe) {
            RecipeSerializer.SHAPED.write(buf, recipe);
        }
    }
}
