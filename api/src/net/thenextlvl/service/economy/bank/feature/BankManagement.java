package net.thenextlvl.service.economy.bank.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.bank.Bank;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * Supported by bank controllers through which banks can be created and deleted.
 *
 * @since 3.0.0
 */
public interface BankManagement extends Feature {
    /**
     * Creates a bank.
     *
     * @param name  the name of the bank
     * @param owner the unique id of the player who will own it
     * @return a lazy effect that produces the new bank and fails if the provider refused to create it, for example
     * because it does not allow several banks with that name
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Bank> createBank(String name, UUID owner);

    /**
     * Deletes a bank with all its money.
     *
     * @param id the {@link Bank#getId() id} of the bank
     * @return a lazy effect that produces {@code true} if the bank was deleted, {@code false} if there was none with
     * that id, and fails if the provider refused to delete it
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteBank(String id);
}
