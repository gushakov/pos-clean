package com.github.posclean.core.model.money;

import com.github.posclean.core.model.InvalidDomainObjectError;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void amountIsNeitherMissingNorNegative() {
        assertThatThrownBy(() -> new Money(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> money("-0.01")).isInstanceOf(InvalidDomainObjectError.class);
        assertThat(money("0").getAmount()).isEqualByComparingTo("0");
    }

    @Test
    void amountHasNoFractionSmallerThanAHundredth() {
        assertThatThrownBy(() -> money("2.505")).isInstanceOf(InvalidDomainObjectError.class);
        // zeros after the hundredths are no fraction
        assertThat(money("2.500")).isEqualTo(money("2.5"));
    }

    @Test
    void equalAmountsAreEqualWhateverScaleTheyWereWrittenWith() {
        assertThat(money("2.5")).isEqualTo(money("2.50"));
        assertThat(money("2")).isEqualTo(money("2.00"));
        assertThat(Money.ZERO).isEqualTo(money("0.00"));
    }

    @Test
    void amountIsKeptWithTwoDecimals() {
        assertThat(money("2.5").getAmount().toPlainString()).isEqualTo("2.50");
        assertThat(money("12").getAmount().toPlainString()).isEqualTo("12.00");
    }

    @Test
    void amountsAreAddedAndMultiplied() {
        assertThat(money("2.50").plus(money("1.95"))).isEqualTo(money("4.45"));
        assertThat(money("2.99").times(3)).isEqualTo(money("8.97"));
    }

    @Test
    void amountIsReadFromWhatWasTyped() {
        assertThat(Money.parse("4.5")).isEqualTo(money("4.50"));
        assertThat(Money.parse(" 12 ")).isEqualTo(money("12.00"));
        assertThat(Money.parse("0.99")).isEqualTo(money("0.99"));
        // nothing to pay is an amount
        assertThat(Money.parse("0")).isEqualTo(Money.ZERO);
        assertThat(Money.parse("0.00")).isEqualTo(Money.ZERO);
    }

    @Test
    void whatIsNoPlainDecimalNumberWithTwoDecimalsAtMostIsNoAmount() {
        for (String text : new String[]{null, "", "  ", "-1", "+1", "4,50", "4.505", "4.", ".5", "1e3",
                "four", "4.50 EUR", "1 000"}) {
            assertThatThrownBy(() -> Money.parse(text))
                    .as("amount typed as <%s>", text)
                    .isInstanceOf(InvalidDomainObjectError.class);
        }
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount));
    }

}
