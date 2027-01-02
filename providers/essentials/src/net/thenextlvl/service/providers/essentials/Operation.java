package net.thenextlvl.service.providers.essentials;

import com.earth2me.essentials.api.Economy;
import com.earth2me.essentials.api.NoLoanPermittedException;
import com.earth2me.essentials.api.UserDoesNotExistException;
import net.ess3.api.MaxMoneyException;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.UUID;

@NullMarked
enum Operation {
    DEPOSIT {
        @Override
        BigDecimal expect(final BigDecimal balance, final BigDecimal amount) {
            return balance.add(amount, Economy.MATH_CONTEXT);
        }

        @Override
        void perform(final UUID owner, final BigDecimal amount)
                throws UserDoesNotExistException, NoLoanPermittedException, MaxMoneyException {
            Economy.add(owner, amount);
        }

        @Override
        BigDecimal shortfall(final BigDecimal expected, final BigDecimal actual) {
            return expected.subtract(actual);
        }
    },
    WITHDRAWAL {
        @Override
        BigDecimal expect(final BigDecimal balance, final BigDecimal amount) {
            return balance.subtract(amount, Economy.MATH_CONTEXT);
        }

        @Override
        void perform(final UUID owner, final BigDecimal amount)
                throws UserDoesNotExistException, NoLoanPermittedException, MaxMoneyException {
            Economy.subtract(owner, amount);
        }

        @Override
        BigDecimal shortfall(final BigDecimal expected, final BigDecimal actual) {
            return actual.subtract(expected);
        }
    },
    REPLACEMENT {
        @Override
        BigDecimal expect(final BigDecimal balance, final BigDecimal amount) {
            return amount;
        }

        @Override
        void perform(final UUID owner, final BigDecimal amount)
                throws UserDoesNotExistException, NoLoanPermittedException, MaxMoneyException {
            Economy.setMoney(owner, amount);
        }

        @Override
        BigDecimal shortfall(final BigDecimal expected, final BigDecimal actual) {
            return expected.subtract(actual).abs();
        }
    };

    /**
     * Returns the balance the operation should lead to.
     */
    abstract BigDecimal expect(BigDecimal balance, BigDecimal amount);

    abstract void perform(UUID owner, BigDecimal amount)
            throws UserDoesNotExistException, NoLoanPermittedException, MaxMoneyException;

    /**
     * Returns how much of the operation is missing, which is not positive if at least the requested amount was moved.
     */
    abstract BigDecimal shortfall(BigDecimal expected, BigDecimal actual);
}
