package net.thenextlvl.service.providers.theneweconomy;

import net.thenextlvl.service.economy.PlayerAccount;
import net.tnemc.core.account.Account;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.UUID;

@NullMarked
final class TNEPlayerAccount extends TNEAccount implements PlayerAccount {
    TNEPlayerAccount(final TNEEconomyController controller, final UUID owner) {
        super(controller, controller.getPlugin(), owner);
    }

    @Override
    Optional<Account> find() {
        return Accounts.find(id).filter(account -> !Accounts.isBank(account));
    }

    @Override
    public UUID getOwner() {
        return id;
    }
}
