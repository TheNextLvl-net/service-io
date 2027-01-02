package net.thenextlvl.service.providers.playerpoints;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.economy.currency.Currency;
import org.black_ixx.playerpoints.PlayerPointsAPI;
import org.black_ixx.playerpoints.config.SettingKey;
import org.black_ixx.playerpoints.util.PointsUtils;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The only currency of PlayerPoints, which are whole numbers that fit into an {@code int}.
 */
@NullMarked
record PointsCurrency(PlayerPointsAPI api) implements Currency {
    static final BigDecimal MAX_BALANCE = BigDecimal.valueOf(Integer.MAX_VALUE);

    @Override
    public String getName() {
        return "points";
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        final var name = amount.abs().compareTo(BigDecimal.ONE) == 0
                ? api.getCurrencyNameSingular()
                : api.getCurrencyNamePlural();
        return LegacyComponentSerializer.legacySection()
                .deserialize(PointsUtils.formatPoints(amount.longValue()) + " " + name);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return Optional.of(LegacyComponentSerializer.legacySection().deserialize(api.getCurrencyNameSingular()));
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return Optional.of(LegacyComponentSerializer.legacySection().deserialize(api.getCurrencyNamePlural()));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(0);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return Optional.of(BigDecimal.valueOf(SettingKey.STARTING_BALANCE.get()));
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return Optional.of(MAX_BALANCE);
    }
}
