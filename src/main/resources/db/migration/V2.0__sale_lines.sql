-- The items entered in a sale, and what detects two writes of the same sale.

-- A save of a sale names the version it was loaded with and fails if the row has
-- another one by then. The sales which exist already were each written once.
alter table sale
    add column version integer not null default 0;

alter table sale
    alter column version drop default;

-- One row per entry of an item, in the order of entry. Description and price are those
-- obtained from the catalog when the item was entered: they are stored here and not
-- looked up again, so no row of this table refers to a product.
create table sale_line
(
    sale_id     varchar(20)    not null references sale (id),
    line_no     integer        not null,
    item_id     varchar(50)    not null,
    description varchar(200)   not null,
    unit_price  numeric(12, 2) not null,
    quantity    integer        not null,
    primary key (sale_id, line_no)
);
