package com.bridge.dto;

public class Universal_DTO<T> {
    // VARIABLES
    private Boolean success;
    private String log;
    private String stackTrace;
    private T data;

    // CONSTRUCTORS
    private Universal_DTO(Boolean success, String log, String stackTrace, T data) {
        this.success = success;
        this.log = log;
        this.stackTrace = stackTrace;
        this.data = data;
    }

    // SUCCESS
    public static <T> Universal_DTO<T> success(String log, T data) {
        return new Universal_DTO(true, log, "", data);
    }
    public static <T> Universal_DTO<T> success(T data) {
        return new Universal_DTO<>(true, "", "", data);
    }

    // ERROR
    public static <T> Universal_DTO<T> error(String log) {
        return new Universal_DTO(false, log, "", null);
    }

    public static <T> Universal_DTO<T> error(String log, T data) {
        return new Universal_DTO<T>(false, log, "", data);
    }

    public static <T> Universal_DTO<T> error(String log, Exception exception) {
        return new Universal_DTO(false, log, exception != null ? exception.toString() : "", null);
    }

    // GETTERS
    public Boolean getSuccess() { return this.success; }
    public String getLog() { return this.log; }
    public String getStackTrace() { return this.stackTrace; }
    public T getData() { return this.data; }
}
