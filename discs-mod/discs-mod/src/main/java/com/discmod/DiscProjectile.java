package com.discmod;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

public class DiscProjectile extends ThrownItemEntity {
    private static final int MAX_BOUNCES = 6;
    private int bounces = 0;
    public int flightTicks = 0; // also used by the renderer for the spin

    public DiscProjectile(EntityType<? extends DiscProjectile> type, World world) {
        super(type, world);
    }

    public DiscProjectile(World world, LivingEntity owner, ItemStack stack) {
        super(ModEntities.DISC, owner, world);
        setItem(stack);
    }

    @Override
    protected Item getDefaultItem() { return ModItems.GOD; }

    @Override
    protected float getGravity() { return 0.015f; } // floats like a frisbee

    @Override
    public void tick() {
        super.tick();
        flightTicks++;
        if (!getWorld().isClient && flightTicks > 120) dropAndDiscard();
    }

    @Override
    protected void onEntityHit(EntityHitResult result) {
        super.onEntityHit(result);
        if (getWorld().isClient) return;
        if (!(getStack().getItem() instanceof DiscItem disc)) return;
        if (!(result.getEntity() instanceof LivingEntity target)) return;
        if (target == getOwner()) return;

        target.damage(getDamageSources().thrown(this, getOwner()), disc.getDamage());

        if (disc.isGod() && target.isDead()
                && target instanceof ServerPlayerEntity victim
                && getOwner() instanceof ServerPlayerEntity killer
                && Networking.banningEnabled(killer)) {
            MinecraftServer server = killer.getServer();
            server.getCommandManager().executeWithPrefix(server.getCommandSource(),
                    "ban " + victim.getGameProfile().getName() + " Slain by the God Disc");
        }
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        // Bounce: reflect the velocity off the face that was hit, losing a little speed.
        Vec3d v = getVelocity();
        Vec3d n = Vec3d.of(hit.getSide().getVector());
        Vec3d out = v.subtract(n.multiply(2 * v.dotProduct(n))).multiply(0.85);
        setVelocity(out);
        setPosition(hit.getPos().add(n.multiply(0.05)));
        velocityModified = true;
        bounces++;
        if (!getWorld().isClient) {
            getWorld().playSound(null, getX(), getY(), getZ(),
                    SoundEvents.ENTITY_ARROW_HIT, SoundCategory.PLAYERS, 0.5f, 1.6f);
            if (bounces > MAX_BOUNCES || out.lengthSquared() < 0.01) dropAndDiscard();
        }
    }

    @Override
    protected void onCollision(HitResult result) {
        super.onCollision(result);
        // Hitting an entity ends the flight; blocks are handled by the bounce above.
        if (!getWorld().isClient && result.getType() == HitResult.Type.ENTITY) dropAndDiscard();
    }

    private void dropAndDiscard() {
        if (isRemoved()) return;
        ItemStack back = getStack().copy();
        back.setCount(1);
        getWorld().spawnEntity(new ItemEntity(getWorld(), getX(), getY(), getZ(), back));
        discard();
    }
}
