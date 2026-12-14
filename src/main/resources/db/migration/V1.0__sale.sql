-- A sale started by a Cashier at the checkout.

-- The id of a sale is a short random string, minted by the application before the sale
-- is saved. The primary key is what detects an id minted twice.
create table sale
(
    id         varchar(20)  not null primary key,
    cashier_id varchar(100) not null
);

create index sale_cashier_id_idx on sale (cashier_id);
