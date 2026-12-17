package ru.insurance.service;

import org.junit.jupiter.api.Test;
import ru.insurance.api.ApiException;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InsuranceServiceTest {
    @Test
    void fixedPriceUsesCatalogAmount() {
        Map<String, Object> product = Map.of(
                "pricingMode", "fixed",
                "basePrice", new BigDecimal("3900.00"));

        assertEquals(new BigDecimal("3900.00"), InsuranceService.quote(product, Map.of()));
    }

    @Test
    void parameterizedPriceUsesBasisAndMinimum() {
        Map<String, Object> product = Map.of(
                "pricingMode", "parameterized",
                "pricingBasis", "object_value",
                "basePrice", new BigDecimal("100.00"),
                "rate", new BigDecimal("0.05"),
                "minimumPrice", new BigDecimal("250.00"));

        assertEquals(new BigDecimal("250.00"),
                InsuranceService.quote(product, Map.of("value", new BigDecimal("1000"))));
        assertEquals(new BigDecimal("1100.00"),
                InsuranceService.quote(product, Map.of("value", new BigDecimal("20000"))));
    }

    @Test
    void parameterizedPriceRequiresTheSelectedObjectProperty() {
        Map<String, Object> product = Map.of(
                "pricingMode", "parameterized",
                "pricingBasis", "days",
                "basePrice", new BigDecimal("100.00"),
                "rate", new BigDecimal("5.00"),
                "minimumPrice", new BigDecimal("0.00"));

        ApiException error = assertThrows(ApiException.class, () -> InsuranceService.quote(product, Map.of()));
        assertEquals(400, error.status());
    }

    @Test
    void applicationTransitionsRequireReviewBeforeIssuing() {
        assertTrue(InsuranceService.canTransitionApplication("new", "in_progress"));
        assertTrue(InsuranceService.canTransitionApplication("in_progress", "under_review"));
        assertTrue(InsuranceService.canTransitionApplication("under_review", "approved"));
        assertFalse(InsuranceService.canTransitionApplication("new", "approved"));
        assertFalse(InsuranceService.canTransitionApplication("approved", "in_progress"));
    }

    @Test
    void closedClaimCannotBeReopened() {
        assertTrue(InsuranceService.canTransitionClaim("new", "in_progress"));
        assertTrue(InsuranceService.canTransitionClaim("in_progress", "closed"));
        assertFalse(InsuranceService.canTransitionClaim("closed", "in_progress"));
    }
}
