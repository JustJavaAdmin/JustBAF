package com.justjava.justbaf.expense.api;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import java.util.UUID;

public record CompleteExpense(@Pattern(regexp="APPROVE|REJECT") @NotNull String action,
                              @Size(max=2000) String comments,
                              @Min(0) long expectedRevision, @NotNull UUID idempotencyKey) {}
