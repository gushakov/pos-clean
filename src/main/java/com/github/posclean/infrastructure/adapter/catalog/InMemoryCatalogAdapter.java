package com.github.posclean.infrastructure.adapter.catalog;

import com.github.posclean.core.model.item.ItemId;
import com.github.posclean.core.model.money.Money;
import com.github.posclean.core.port.catalog.CatalogItem;
import com.github.posclean.core.port.catalog.CatalogOperationsOutputPort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A stub of the product catalog: a handful of items held in memory. The catalog of a
 * real store is another system; this adapter stands where its client would.
 */
@Component
public class InMemoryCatalogAdapter implements CatalogOperationsOutputPort {

    private static final Map<ItemId, CatalogItem> ITEMS = Stream.of(
                    item("1001", "Tofu, 400 g", "2.50"),
                    item("1002", "Veggie burger", "4.25"),
                    item("1003", "Oat milk, 1 l", "1.95"),
                    item("1004", "Sourdough bread", "3.80"),
                    item("1005", "Apples, 1 kg", "2.99"))
            .collect(Collectors.toUnmodifiableMap(CatalogItem::getItemId, Function.identity()));

    @Override
    public Optional<CatalogItem> findItem(ItemId itemId) {
        return Optional.ofNullable(ITEMS.get(itemId));
    }

    private static CatalogItem item(String itemId, String description, String price) {
        return new CatalogItem(new ItemId(itemId), description, new Money(new BigDecimal(price)));
    }

}
