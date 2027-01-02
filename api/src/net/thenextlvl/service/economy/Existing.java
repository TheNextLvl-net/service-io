package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;

import java.util.Iterator;
import java.util.Set;

/**
 * Collects the accounts that exist, one after another, so that a provider is not flooded with a request per player.
 */
final class Existing {
    private Existing() {
    }

    static Effect<Set<PlayerAccount>> collect(
            final Iterator<PlayerAccount> accounts, final Set<PlayerAccount> existing
    ) {
        return Effect.defer(() -> {
            if (!accounts.hasNext()) return Effect.succeed(Set.copyOf(existing));
            final var account = accounts.next();
            return account.exists().tap(exists -> {
                if (exists) existing.add(account);
            }).flatMap(ignored -> collect(accounts, existing));
        });
    }
}
