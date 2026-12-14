package com.github.posclean.infrastructure.adapter.web.checkout;

import com.github.posclean.core.usecase.checkout.ProcessSaleInputPort;
import com.github.posclean.infrastructure.adapter.web.WebController;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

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

}
