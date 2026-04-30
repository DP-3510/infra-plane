package com.bridge.dto;

public class UniversalResult_DTO<T> {
    // VARIABLES
    private Boolean success;
    private String log;
    private String stackTrace;
    private T data;

    // CONSTRUCTORS
    private UniversalResult_DTO(Boolean success, String log, String stackTrace, T data) {
        this.success = success;
        this.log = log;
        this.stackTrace = stackTrace;
        this.data = data;
    }

    // SUCCESS
    public static <T> UniversalResult_DTO<T> success(String log, T data) {
        return new UniversalResult_DTO(true, log, "", data);
    }
    public static <T> UniversalResult_DTO<T> success(T data) {
        return new UniversalResult_DTO<>(true, "", "", data);
    }

    // ERROR
    public static <T> UniversalResult_DTO<T> error(String log) {
        return new UniversalResult_DTO(false, log, "", null);
    }

    public static <T> UniversalResult_DTO<T> error(String log, T data) {
        return new UniversalResult_DTO<T>(false, log, "", data);
    }

    public static <T> UniversalResult_DTO<T> error(String log, Exception exception) {
        return new UniversalResult_DTO(false, log, exception != null ? exception.toString() : "", null);
    }

    // GETTERS
    public Boolean getSuccess() { return this.success; }
    public String getLog() { return this.log; }
    public String getStackTrace() { return this.stackTrace; }
    public T getData() { return this.data; }
}
