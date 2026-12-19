package com.justjava.justbaf.expense.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ExpenseRequest(UUID id, String purpose, BigDecimal amount, String currency, String outcome,
                             long revision, String taskId, boolean actionable, Instant createdAt) {}
