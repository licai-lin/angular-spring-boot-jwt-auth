package com.springx.authdemo.auth;

import java.util.regex.Pattern;

import com.springx.authdemo.common.exception.InvalidFieldException;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 24;
    public static final String REQUIREMENTS = "Use " + MIN_LENGTH + " to " + MAX_LENGTH
            + " characters with at least one uppercase letter, one lowercase letter, and one special"
            + " character (punctuation or symbol).";

    private static final Pattern UPPERCASE = Pattern.compile("\\p{Lu}");
    private static final Pattern LOWERCASE = Pattern.compile("\\p{Ll}");
    private static final Pattern SPECIAL = Pattern.compile("[\\p{P}\\p{S}]");

    private PasswordPolicy() {
    }

    public static void validateNew(String password, String field) {
        int length = password.codePointCount(0, password.length());
        if (length < MIN_LENGTH || length > MAX_LENGTH
                || !UPPERCASE.matcher(password).find()
                || !LOWERCASE.matcher(password).find()
                || !SPECIAL.matcher(password).find()) {
            throw new InvalidFieldException(field, REQUIREMENTS);
        }
    }
}
