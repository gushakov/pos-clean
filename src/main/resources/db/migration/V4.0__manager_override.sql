-- The override of a Manager, and the line it authorizes.

-- The Manager whose override the sale holds and has not spent. No value for a sale
-- which holds none, which is the ordinary case: it is set when a Manager authorizes an
-- override and cleared by the operation which spends it.
alter table sale
    add column override_granted_by varchar(100);

-- An item entered without an identifier, at a price the Cashier typed, has no item id.
alter table sale_line
    alter column item_id drop not null;

-- The Manager whose override authorized the price of the line. No value when the price
-- is the one obtained for the item.
alter table sale_line
    add column price_authorized_by varchar(100);

-- Where the description and the price of a line came from is said by the item, by the
-- Manager, or by both: never by neither.
alter table sale_line
    add constraint sale_line_item_or_authorized_price
        check (item_id is not null or price_authorized_by is not null);
