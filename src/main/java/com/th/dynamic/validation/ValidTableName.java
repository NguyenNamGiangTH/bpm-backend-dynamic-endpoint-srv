package com.th.dynamic.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.*;
import java.util.regex.Pattern;

/**
 * Validation annotation for table names
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidTableName.TableNameValidator.class)
@Documented
public @interface ValidTableName {

    String message() default "Invalid table name";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class TableNameValidator implements ConstraintValidator<ValidTableName, String> {

        // Pattern for valid table names (alphanumeric, underscore, dot for schema.table)
        private static final Pattern TABLE_NAME_PATTERN =
                Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]*(?:\\.[a-zA-Z][a-zA-Z0-9_]*)?$");

        @Override
        public boolean isValid(String tableName, ConstraintValidatorContext context) {
            if (tableName == null || tableName.trim().isEmpty()) {
                return false;
            }

            String trimmed = tableName.trim();

            // Check pattern
            if (!TABLE_NAME_PATTERN.matcher(trimmed).matches()) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                                "Table name must contain only alphanumeric characters and underscores, " +
                                        "starting with a letter. Schema prefix is allowed (schema.table)")
                        .addConstraintViolation();
                return false;
            }

            // Check length
            if (trimmed.length() > 128) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                                "Table name must not exceed 128 characters")
                        .addConstraintViolation();
                return false;
            }

            return true;
        }
    }
}
