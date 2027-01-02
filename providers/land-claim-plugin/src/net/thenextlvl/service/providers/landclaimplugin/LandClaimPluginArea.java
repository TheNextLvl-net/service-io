package net.thenextlvl.service.providers.landclaimplugin;

import net.thenextlvl.service.protection.Area;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record LandClaimPluginArea(ClaimProfile profile) implements Area {
    @Override
    public String getId() {
        return profile.getProfileId().toString();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return profile.isAdminClaim() ? Set.of() : Set.of(profile.getOwnerId());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(profile.getMemberRoles().keySet());
        members.addAll(profile.getTrustedPlayerFlags().keySet());
        members.remove(profile.getOwnerId());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(profile) ? Optional.of(type.cast(profile)) : Optional.empty();
    }
}
