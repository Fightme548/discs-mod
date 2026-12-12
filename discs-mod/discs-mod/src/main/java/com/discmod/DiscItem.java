package com.discmod;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

public class DiscItem extends Item {
    private final float damage;
    private final boolean god;

    public DiscItem(Settings settings, float damage, boolean god) {
        super(settings);
        this.damage = damage;
        this.god = god;
    }

    public float getDamage() { return damage; }
    public boolean isGod() { return god; }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        ItemStack stack = user.getStackInHand(hand);
        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.6f, 1.2f);
        if (!world.isClient) {
            ItemStack thrown = stack.copy();
            thrown.setCount(1);
            DiscProjectile d = new DiscProjectile(world, user, thrown);
            d.setVelocity(user, user.getPitch(), user.getYaw(), 0f, 1.6f, 1f);
            world.spawnEntity(d);
        }
        stack.decrement(1); // the disc drops back as an item where it lands
        return TypedActionResult.success(stack, world.isClient());
    }
}
