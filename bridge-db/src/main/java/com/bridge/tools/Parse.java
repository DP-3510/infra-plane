package com.bridge.tools;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

public class Parse {
    // CHARS
    public static String toString(String varName, String varValue) {
        if (varValue == null || varValue.isBlank())
            throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] is null or empty, expected variable type [String].");

        return varValue;
    }

    public static char[] toCharArray(String varName, String varValue) {
        if (varValue == null || varValue.isBlank()) {
            throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] is null or empty, expected variable type [Char[]].");
        }
        return varValue.toCharArray();
    }

    // INT
    public static int toInt(String varName, String varValue) {
        try {
            if (varValue == null || varValue.isBlank()) {
                throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] is null or empty, expected variable type [Int].");
            }

            return Integer.parseInt(varValue);
        }
        catch (NumberFormatException e) {
            throw new IllegalStateException("[EXCEPTION] Exception while parsing variable [" + varName + "], [" + e + "].");
        }
    }

    public static int port(String varName, String varValue) {
        int port = toInt(varName, varValue);
        if (port < 1 || port > 65535) {
            throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] out of valid port range [1-65535].");
        }

        return port;
    }

    // BOOLEAN
    public static boolean toBoolean(String varName, String varValue) {
        if (varValue == null || varValue.isBlank()) {
            throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] is null or empty, expected variable type [Boolean].");
        }

        if (!varValue.equalsIgnoreCase("true") && !varValue.equalsIgnoreCase("false")) {
            throw new IllegalStateException("[EXCEPTION] Variable [" + varName + "] is not a valid boolean.");
        }
        return Boolean.parseBoolean(varValue);
    }

    public static String toSha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = md.digest(input.getBytes(StandardCharsets.UTF_8));

            StringBuilder hex = new StringBuilder();
            for (int i = 0;i < hashBytes.length; i++) {
                String s = Integer.toHexString(0xff & hashBytes[i]);
                if (s.length() == 1) hex.append('0');
                hex.append(s);
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available");
        }
    }

    public static String toSha256(char[] input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
    
            byte[] inputBytes = new String(input).getBytes(StandardCharsets.UTF_8);
            byte[] hashBytes = md.digest(inputBytes);
    
            StringBuilder hex = new StringBuilder();
            for (int i = 0; i < hashBytes.length; i++) {
                String s = Integer.toHexString(0xff & hashBytes[i]);
                if (s.length() == 1) {
                    hex.append('0');
                }
                hex.append(s);
            }
    
            // Optional cleanup
            Arrays.fill(inputBytes, (byte) 0);
    
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 not available");
        }
    }
}

