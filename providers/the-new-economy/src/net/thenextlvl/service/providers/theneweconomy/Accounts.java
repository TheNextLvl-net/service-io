package net.thenextlvl.service.providers.theneweconomy;

import net.tnemc.core.TNECore;
import net.tnemc.core.account.Account;
import net.tnemc.core.account.SharedAccount;
import net.tnemc.core.account.shared.Member;
import net.tnemc.core.account.shared.MemberPermissions;
import net.tnemc.core.actions.response.AccountResponse;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Tells banks from the other accounts, which TheNewEconomy keeps in one map.
 */
@NullMarked
final class Accounts {
    private Accounts() {
    }

    static Stream<Account> all() {
        return TNECore.eco().account().getAccounts().values().stream();
    }

    static Optional<Account> find(final UUID id) {
        return TNECore.eco().account().findAccount(id);
    }

    static Optional<SharedAccount> findBank(final UUID id) {
        return find(id).filter(Accounts::isBank).map(SharedAccount.class::cast);
    }

    static boolean isBank(final Account account) {
        return account instanceof final SharedAccount shared && findOwner(shared).isPresent();
    }

    /**
     * Returns the owner of a shared account. Accounts of towns and factions have none; the SQL storage loads them with
     * their own id as the owner. The YAML storage does not load owners at all, but it loads permissions.
     */
    static Optional<UUID> findOwner(final SharedAccount account) {
        final var owner = account.getOwner();
        if (owner != null && !owner.equals(account.getIdentifier())) return Optional.of(owner);
        return account.getMembers().values().stream()
                .filter(member -> member.hasPermission(MemberPermissions.OWNERSHIP))
                .map(Member::getId)
                .findFirst();
    }

    /**
     * Deletes an account. TheNewEconomy reports success even if the deletion failed.
     */
    static boolean delete(final UUID id) {
        final var response = TNECore.eco().account().deleteAccount(id);
        if (response == AccountResponse.DOESNT_EXIST) return false;
        if (!response.success() || find(id).isPresent())
            throw new IllegalStateException("TheNewEconomy did not delete the account " + id);
        return true;
    }
}
