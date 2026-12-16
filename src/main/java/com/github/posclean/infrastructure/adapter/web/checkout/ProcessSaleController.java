package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.usecase.checkout.ProcessSaleInputPort;
import com.github.posclean.infrastructure.adapter.web.WebController;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@WebController
@RequiredArgsConstructor
public class ProcessSaleController {

    // a use case is a prototype: each request obtains its own instance
    private final ObjectProvider<ProcessSaleInputPort> useCase;

    @GetMapping("/checkout")
    public void cashierVisitsCheckout() {
        useCase.getObject().cashierVisitsCheckout();
    }

    @PostMapping("/sales")
    public void cashierStartsNewSale() {
        useCase.getObject().cashierStartsNewSale();
    }

    @GetMapping("/sales/{saleId}")
    public void cashierRequestsRecovery(@PathVariable String saleId) {
        useCase.getObject().cashierRequestsRecovery(saleId);
    }

    /*
        What the Cashier entered is handed over as it arrived, missing or not: whether it
        makes an item identifier and a quantity is for the use case to say and to present.
     */
    @PostMapping("/sales/{saleId}/lines")
    public void cashierEntersItem(@PathVariable String saleId,
                                  @RequestParam(required = false) String itemId,
                                  @RequestParam(required = false) String quantity) {
        useCase.getObject().cashierEntersItem(saleId, itemId, quantity);
    }

    @PostMapping("/sales/{saleId}/end-of-item-entry")
    public void cashierEndsItemEntry(@PathVariable String saleId) {
        useCase.getObject().cashierEndsItemEntry(saleId);
    }

    /*
        The request is the Cashier's, as every request of this register: the Manager is
        known to the use case by the code, which is handed over as it arrived.
     */
    @PostMapping("/sales/{saleId}/override")
    public void managerAuthorizesOverride(@PathVariable String saleId,
                                          @RequestParam(required = false) String overrideCode) {
        useCase.getObject().managerAuthorizesOverride(saleId, overrideCode);
    }

    @PostMapping("/sales/{saleId}/lines/at-manual-price")
    public void cashierEntersItemAtManualPrice(@PathVariable String saleId,
                                               @RequestParam(required = false) String description,
                                               @RequestParam(required = false) String price,
                                               @RequestParam(required = false) String quantity) {
        useCase.getObject().cashierEntersItemAtManualPrice(saleId, description, price, quantity);
    }

}
