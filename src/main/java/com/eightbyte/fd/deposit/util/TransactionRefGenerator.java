
package com.eightbyte.fd.deposit.util;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class TransactionRefGenerator {

    public String generate(String clientId, String idempotencyKey) {

        String input = clientId + ":" + idempotencyKey;

        UUID uuid = UUID.nameUUIDFromBytes(
                input.getBytes(StandardCharsets.UTF_8)
        );

        String hex = uuid.toString().replace("-", "");

        return "FD" + hex.substring(0, 18);
    }
}
