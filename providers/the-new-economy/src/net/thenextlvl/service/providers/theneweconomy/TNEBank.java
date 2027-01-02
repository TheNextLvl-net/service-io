package net.thenextlvl.service.providers.theneweconomy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankAction;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import net.tnemc.core.account.SharedAccount;
import net.tnemc.core.account.shared.Member;
import net.tnemc.core.account.shared.MemberPermissions;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
final class TNEBank extends TNEAccount implements Bank, BankMembers {
    private static final Set<MemberPermissions> MEMBER_PERMISSIONS = Set.of(
            MemberPermissions.BALANCE, MemberPermissions.DEPOSIT, MemberPermissions.WITHDRAW
    );

    private final String name;

    TNEBank(final TNEBankController controller, final SharedAccount account) {
        super(controller, controller.getPlugin(), account.getIdentifier());
        this.name = account.getName();
    }

    @Override
    Optional<SharedAccount> find() {
        return Accounts.findBank(id);
    }

    @Override
    public String getId() {
        return id.toString();
    }

    @Override
    public String getName() {
        return find().map(SharedAccount::getName).orElse(name);
    }

    @Override
    public Optional<UUID> getOwner() {
        return find().flatMap(Accounts::findOwner);
    }

    @Override
    public Effect<Boolean> isAllowed(final UUID player, final BankAction action) {
        return Effect.of(() -> find().map(account -> isOwner(account, player)
                || findMember(account, player).filter(member -> member.hasPermission(switch (action) {
                    case VIEW -> MemberPermissions.BALANCE;
                    case DEPOSIT -> MemberPermissions.DEPOSIT;
                    case WITHDRAW -> MemberPermissions.WITHDRAW;
                })).isPresent()).orElse(false));
    }

    @Override
    public Effect<Set<UUID>> getMembers() {
        return Effect.of(() -> find()
                .map(account -> account.getMembers().values().stream()
                        .filter(TNEBank::isActive)
                        .map(Member::getId)
                        .filter(member -> !isOwner(account, member))
                        .collect(Collectors.toUnmodifiableSet()))
                .orElseGet(Set::of));
    }

    @Override
    public Effect<Boolean> addMember(final UUID player) {
        return Effect.of(() -> {
            final var account = require();
            synchronized (account) {
                if (isOwner(account, player) || findMember(account, player).isPresent()) return false;
                MEMBER_PERMISSIONS.forEach(permission -> account.addPermission(player, permission, true));
                return true;
            }
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * TheNewEconomy never deletes members from its storage, so a member that is only taken out of the map is back after
     * a restart. Denying all of their permissions is saved.
     */
    @Override
    public Effect<Boolean> removeMember(final UUID player) {
        return Effect.of(() -> {
            final var account = require();
            synchronized (account) {
                if (isOwner(account, player)) return false;
                final var member = findMember(account, player).orElse(null);
                if (member == null) return false;
                MEMBER_PERMISSIONS.forEach(permission -> account.addPermission(player, permission, false));
                List.copyOf(member.getPermissions().keySet()).forEach(permission ->
                        account.addPermission(player, permission, false));
                return true;
            }
        });
    }

    static boolean belongsTo(final SharedAccount account, final UUID player) {
        return isOwner(account, player) || findMember(account, player).isPresent();
    }

    private SharedAccount require() {
        return find().orElseThrow(() -> new IllegalStateException("The bank " + id + " no longer exists"));
    }

    private static boolean isOwner(final SharedAccount account, final UUID player) {
        return Accounts.findOwner(account).filter(player::equals).isPresent();
    }

    private static Optional<Member> findMember(final SharedAccount account, final UUID player) {
        return account.findMember(player).filter(TNEBank::isActive);
    }

    private static boolean isActive(final Member member) {
        return member.getPermissions().isEmpty() || member.getPermissions().containsValue(true);
    }
}
