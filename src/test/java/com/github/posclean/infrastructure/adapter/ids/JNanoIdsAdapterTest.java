package com.github.posclean.infrastructure.adapter.ids;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class JNanoIdsAdapterTest {

    JNanoIdsAdapter adapter = new JNanoIdsAdapter();

    @RepeatedTest(20)
    void saleIdIsSixCharactersAHumanCanReadAndType() {
        String id = adapter.newSaleId().getValue();

        assertThat(id).hasSize(6).matches("[2-9A-HJ-NP-Z]+");
    }

    @Test
    void alphabetHasNoCharacterMistakenForAnother() {
        assertThat(JNanoIdsAdapter.ALPHABET).doesNotContain("0", "O", "1", "I");
    }

    @Test
    void twoSaleIdsDiffer() {
        assertThat(adapter.newSaleId()).isNotEqualTo(adapter.newSaleId());
    }

}
