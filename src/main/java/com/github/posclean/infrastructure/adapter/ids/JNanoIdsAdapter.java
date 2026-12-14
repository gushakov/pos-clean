package com.github.posclean.infrastructure.adapter.ids;

import com.aventrix.jnanoid.jnanoid.NanoIdUtils;
import com.github.posclean.core.model.sale.SaleId;
import com.github.posclean.core.port.ids.IdsOperationsOutputPort;
import org.springframework.stereotype.Component;

/**
 * Mints identifiers as short random strings (NanoID).
 *
 * <p>An identifier is read on a receipt and typed back by a human, so the alphabet is
 * small: digits and capital letters, without the characters which are mistaken for one
 * another (0 and O, 1 and I). Six characters out of 32 give about a billion identifiers.
 * Uniqueness is not guaranteed here: the primary key of the table is what detects a
 * repeated identifier.
 */
@Component
public class JNanoIdsAdapter implements IdsOperationsOutputPort {

    static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    static final int LENGTH = 6;

    private static final char[] ALPHABET_CHARS = ALPHABET.toCharArray();

    @Override
    public SaleId newSaleId() {
        return new SaleId(NanoIdUtils.randomNanoId(
                NanoIdUtils.DEFAULT_NUMBER_GENERATOR, ALPHABET_CHARS, LENGTH));
    }

}
