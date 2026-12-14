package com.github.posclean.core.model.user;

import lombok.Value;

import static com.github.posclean.core.model.DomainValidation.notBlank;

/**
 * Identifies an authenticated user of the system: a Cashier or a Manager.
 */
@Value
public class UserId {

    String value;

    public UserId(String value) {
        this.value = notBlank(value, "User id");
    }

}
