package com.northstar.banking.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;

public final class BankSql {
    private BankSql() {}

    public static String load(String filename) {
        try {
            return new ClassPathResource("sql/" + filename).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the SQL resource " + filename, e);
        }
    }
}
