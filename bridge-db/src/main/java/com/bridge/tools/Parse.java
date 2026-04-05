package com.bridge.tools;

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
}
