package com.bridge.security;

import com.bridge.models.Service_Model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;

public class Auth {

    // FUNCTIONS
    public static boolean service(Optional<Service_Model> optionalService, String AUTH_CLEAR_KEY) {
        if (optionalService.isEmpty()) return false;

        if (!optionalService.get().getIsActive()) return false;
        String calculateHash = hashKey(AUTH_CLEAR_KEY);

        return calculateHash.equals(optionalService.get().getAUTH_HASH_KEY());
    }

    private static String hashKey(String AUTH_CLEAR_KEY) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = messageDigest.digest(AUTH_CLEAR_KEY.getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < hashBytes.length; i++) {
                String s = Integer.toHexString(0xff & hashBytes[i]);

                if (s.length() == 1) hex.append('0');
                hex.append(s);
            }
            return hex.toString();

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalArgumentException("SHA-256 not available");
        }
    }
}
