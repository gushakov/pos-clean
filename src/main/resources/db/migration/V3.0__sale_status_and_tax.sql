-- Where a sale stands, and the tax it was given when its item entry ended.

-- The name of the status, as the model has it. The sales which exist already have all
-- been left in item entry.
alter table sale
    add column status varchar(30) not null default 'ITEM_ENTRY';

alter table sale
    alter column status drop default;

-- The tax is obtained from the tax calculator when item entry ends, stored then and not
-- calculated again. It has no value before that. The total with taxes is not stored:
-- it is the sum of the lines and of this amount.
alter table sale
    add column tax numeric(12, 2);
