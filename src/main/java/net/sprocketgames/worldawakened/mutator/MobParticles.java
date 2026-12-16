package net.sprocketgames.worldawakened.mutator;

import java.util.List;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.sprocketgames.worldawakened.carrier.WorldAwakenedOwnedCarrierAttachments;
import net.sprocketgames.worldawakened.mutator.WorldAwakenedVisualParticleEmitters.EmitterDefinition;

/** Transient, server-only cache. The persisted emitter list remains authoritative. */
public record MobParticles(List<EmitterDefinition> emitters) {
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<MobParticles>> TYPE =
            WorldAwakenedOwnedCarrierAttachments.ATTACHMENT_TYPES.register("mob_particles",
                    () -> AttachmentType.builder(() -> new MobParticles(List.of())).build());

    public static void register() {
        // Initialize the deferred registration before the attachment registry fires.
    }

    static void refresh(Mob mob) {
        if (mob.getPersistentData().contains(WorldAwakenedVisualParticleEmitters.WA_VISUAL_PARTICLE_EMITTERS)) {
            var values = WorldAwakenedVisualParticleEmitters.readEmitters(mob.getPersistentData());
            if (!values.isEmpty()) {
                mob.setData(TYPE, new MobParticles(List.copyOf(values)));
                return;
            }
        }
        if (mob.hasData(TYPE)) mob.removeData(TYPE);
    }
}
