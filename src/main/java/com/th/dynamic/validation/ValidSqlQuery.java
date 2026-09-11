package com.th.dynamic.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.*;
import java.util.regex.Pattern;

/**
 * Validation annotation for SQL queries
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidSqlQuery.SqlQueryValidator.class)
@Documented
public @interface ValidSqlQuery {

    String message() default "Invalid SQL query";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /**
     * Allow only SELECT statements
     */
    boolean selectOnly() default false;

    /**
     * Maximum query length
     */
    int maxLength() default 10000;

    class SqlQueryValidator implements ConstraintValidator<ValidSqlQuery, String> {

        private boolean selectOnly;
        private int maxLength;

        // Dangerous SQL patterns to prevent
        private static final Pattern[] DANGEROUS_PATTERNS = {
                Pattern.compile("(?i)\\b(DROP|TRUNCATE|DELETE)\\s+(TABLE|DATABASE|SCHEMA)", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bALTER\\s+TABLE", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bGRANT\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bREVOKE\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bCREATE\\s+(USER|ROLE)", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bDROP\\s+(USER|ROLE)", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bSHUTDOWN\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bEXEC(UTE)?\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bxp_cmdshell\\b", Pattern.CASE_INSENSITIVE),
                Pattern.compile("(?i)\\bsp_configure\\b", Pattern.CASE_INSENSITIVE)
        };

        @Override
        public void initialize(ValidSqlQuery constraintAnnotation) {
            this.selectOnly = constraintAnnotation.selectOnly();
            this.maxLength = constraintAnnotation.maxLength();
        }

        @Override
        public boolean isValid(String query, ConstraintValidatorContext context) {
            if (query == null || query.trim().isEmpty()) {
                return false;
            }

            String trimmedQuery = query.trim();

            // Check length
            if (trimmedQuery.length() > maxLength) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(
                                "Query length must not exceed " + maxLength + " characters")
                        .addConstraintViolation();
                return false;
            }

            // Check for dangerous patterns
            for (Pattern pattern : DANGEROUS_PATTERNS) {
                if (pattern.matcher(trimmedQuery).find()) {
                    context.disableDefaultConstraintViolation();
                    context.buildConstraintViolationWithTemplate(
                                    "Query contains potentially dangerous operations")
                            .addConstraintViolation();
                    return false;
                }
            }

            // Check if only SELECT is allowed
            if (selectOnly) {
                String upperQuery = trimmedQuery.toUpperCase();
                if (!upperQuery.startsWith("SELECT") && !upperQuery.startsWith("WITH")) {
                    context.disableDefaultConstraintViolation();
                    context.buildConstraintViolationWithTemplate(
                                    "Only SELECT queries are allowed")
                            .addConstraintViolation();
                    return false;
                }
            }

            return true;
        }
    }
}