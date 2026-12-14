package com.github.posclean.core.model.sale;

import com.github.posclean.core.model.InvalidDomainObjectError;
import com.github.posclean.core.model.user.UserId;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SaleTest {

    static final UserId CASHIER = new UserId("cashier");

    @Test
    void saleCannotBeBuiltWithoutIdOrCashier() {
        assertThatThrownBy(() -> Sale.builder().cashierId(CASHIER).build())
                .isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> Sale.builder().id(new SaleId("7K3QWD")).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void salesAreEqualByIdOnly() {
        Sale sale = Sale.builder().id(new SaleId("7K3QWD")).cashierId(CASHIER).build();
        Sale sameId = Sale.builder().id(new SaleId("7K3QWD")).cashierId(new UserId("other")).build();
        Sale otherId = Sale.builder().id(new SaleId("B9XM2P")).cashierId(CASHIER).build();

        assertThat(sale).isEqualTo(sameId).isNotEqualTo(otherId);
    }

    @Test
    void saleIdIsNotBlank() {
        assertThatThrownBy(() -> new SaleId(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new SaleId(" ")).isInstanceOf(InvalidDomainObjectError.class);
        assertThat(new SaleId("7K3QWD").getValue()).isEqualTo("7K3QWD");
    }

    @Test
    void userIdIsNotBlank() {
        assertThatThrownBy(() -> new UserId(null)).isInstanceOf(InvalidDomainObjectError.class);
        assertThatThrownBy(() -> new UserId("  ")).isInstanceOf(InvalidDomainObjectError.class);
    }

}
