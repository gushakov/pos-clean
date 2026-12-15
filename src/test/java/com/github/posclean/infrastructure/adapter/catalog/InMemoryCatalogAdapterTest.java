package com.github.posclean.infrastructure.adapter.catalog;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryCatalogAdapterTest {

    InMemoryCatalogAdapter adapter = new InMemoryCatalogAdapter();

    @Test
    void itemOfTheCatalogIsFoundWithItsDescriptionAndPrice() {
        assertThat(adapter.findItem(new ItemId("1001")))
                .hasValueSatisfying(item -> {
                    assertThat(item.getItemId()).isEqualTo(new ItemId("1001"));
                    assertThat(item.getDescription()).isEqualTo("Tofu, 400 g");
                    assertThat(item.getPrice()).isEqualTo(new Money(new BigDecimal("2.50")));
                });
    }

    @Test
    void idWhichTheCatalogDoesNotKnowIsAnAnswerAndNoFault() {
        assertThat(adapter.findItem(new ItemId("9999"))).isEmpty();
    }

}
