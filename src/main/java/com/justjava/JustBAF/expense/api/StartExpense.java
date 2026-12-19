package com.justjava.justbaf.expense.api;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record StartExpense(@NotBlank @Size(max=500) String purpose,
                           @NotNull @DecimalMin("0.01") @Digits(integer=17, fraction=2) BigDecimal amount,
                           @NotNull UUID idempotencyKey) {}
