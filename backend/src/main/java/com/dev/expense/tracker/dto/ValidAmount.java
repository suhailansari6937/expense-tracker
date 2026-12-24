package com.dev.expense.tracker.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.math.BigDecimal;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidAmount.Validator.class)
public @interface ValidAmount {
    String message() default "Amount must be between 0.01 and 9999999999999.99 with at most two decimal places";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<ValidAmount, BigDecimal> {
        private static final BigDecimal LIMIT = new BigDecimal("1E13");

        @Override
        public boolean isValid(BigDecimal value, ConstraintValidatorContext context) {
            // Validate the original decimal before converting to the existing Double field.
            // Below 10^13, adjacent cent amounts remain distinguishable.
            return value == null || (value.signum() > 0 && value.compareTo(LIMIT) < 0
                    && value.stripTrailingZeros().scale() <= 2);
        }
    }
}
