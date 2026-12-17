package jcm.realboats.mixin;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractBoat.class)
public abstract class BoatMixin extends Entity {
    @Shadow private float deltaRotation;

    @Unique private Vec3 jcm$velocity = Vec3.ZERO;
    @Unique private float jcm$spin;
    @Unique private float jcm$spinBeforeInput;

    private BoatMixin(EntityType<?> type, Level level) { super(type, level); }

    @Unique
    private boolean jcm$afloat() {
        return level().getFluidState(blockPosition()).is(FluidTags.WATER)
            || level().getFluidState(blockPosition().below()).is(FluidTags.WATER);
    }

    @Inject(method = "floatBoat", at = @At("HEAD"))
    private void jcm$save(CallbackInfo ci) {
        jcm$velocity = getDeltaMovement();
        jcm$spin = deltaRotation;
    }

    @Inject(method = "floatBoat", at = @At("TAIL"))
    private void jcm$hull(CallbackInfo ci) {
        if (!jcm$afloat()) return;
        double yaw = Math.toRadians(getYRot());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double forward = jcm$velocity.x * fx + jcm$velocity.z * fz;
        double side = jcm$velocity.x * fz - jcm$velocity.z * fx;

        forward -= forward * (0.015 + 0.21 * Math.abs(forward)); // water drag grows with speed
        side *= 0.82;                                            // keel: slides a bit in turns

        double swell = Math.sin(tickCount * 0.11 + getX() * 0.3 + getZ() * 0.3) * 0.004;
        setDeltaMovement(fx * forward + fz * side,
                         getDeltaMovement().y + swell,
                         fz * forward - fx * side);
        deltaRotation = jcm$spin * 0.94f;                        // turning carries momentum
    }

    @Inject(method = "controlBoat", at = @At("HEAD"))
    private void jcm$beforeInput(CallbackInfo ci) {
        jcm$spinBeforeInput = deltaRotation;
    }

    @Inject(method = "controlBoat", at = @At("TAIL"))
    private void jcm$heavyRudder(CallbackInfo ci) {
        if (!jcm$afloat()) return;
        float added = deltaRotation - jcm$spinBeforeInput;
        float fixedRotation = jcm$spinBeforeInput + added * 0.5f;
        setYRot(getYRot() - (deltaRotation - fixedRotation));
        deltaRotation = fixedRotation;
    }
}
