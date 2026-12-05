package io.github.vacton.abyss.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * A tougher zombie native to the Abyss. Drops Darkness Essence (see its loot table).
 *
 * A zombie made by the Summon power has an owner (the player who summoned it). It never attacks
 * its owner, and it attacks every other living thing except other Abyss Zombies.
 * The owner is not saved: after the world is reloaded, the zombie is hostile to everyone, like a wild one.
 */
public class AbyssZombie extends Zombie {

    /** The summoner, or null for a wild zombie. */
    private UUID ownerUuid;

    public AbyssZombie(EntityType<? extends AbyssZombie> type, Level level) {
        super(type, level);
    }

    /** Vanilla zombie attributes with more health, applied through the attribute registry. */
    public static AttributeSupplier.Builder createAbyssAttributes() {
        return Zombie.createAttributes()
                .add(Attributes.MAX_HEALTH, 30.0);
    }

    public void setOwner(Player owner) {
        this.ownerUuid = owner.getUUID();
        this.setTarget(null);
    }

    private boolean isOwner(LivingEntity entity) {
        return ownerUuid != null && ownerUuid.equals(entity.getUUID());
    }

    @Override
    protected void addBehaviourGoals() {
        super.addBehaviourGoals();
        // Only summoned zombies (ownerUuid != null) go after anything alive. Wild ones keep vanilla behaviour.
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                (target, level) -> ownerUuid != null && !(target instanceof AbyssZombie)));
    }

    /** The target-finding goals use this, so the owner is never picked as a target. */
    @Override
    public boolean canAttack(LivingEntity target) {
        return !isOwner(target) && super.canAttack(target);
    }

    /** Also covers "the owner hit me": revenge goals try to target the attacker. */
    @Override
    public void setTarget(LivingEntity target) {
        if (target != null && isOwner(target)) {
            return;
        }
        super.setTarget(target);
    }
}
