package ufcg.software.engineering.trip.share.service.utils;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import tools.jackson.databind.json.JsonMapper;

public final class PlanningConfirmation {
    private PlanningConfirmation() {}

    public static String token(JsonMapper mapper, Object content) {
        byte[] encoded = mapper.writeValueAsBytes(content);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encoded));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
