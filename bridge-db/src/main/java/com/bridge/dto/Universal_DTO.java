package com.bridge.dto;

import static com.mongodb.client.model.Filters.elemMatch;

import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Universal_DTO<T> {
    
    private static final String RESET = "\u001B[0m";
    private static final String GREEN  = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String RED    = "\u001B[31m";

    public enum LogStatus {
        INFO,
        WARNING,
        ERROR,
        EXCEPTION
    }
    
    // VARIABLES
    private Boolean success;
    private LocalDateTime createdAt;
    private LogStatus logStatus;

    private String log;
    private String stackTrace;

    private T data;

    // CONSTRUCTORS
    private Universal_DTO(Boolean success, LogStatus logStatus,
        String message, String stackTrace, T data
    ) {
        this.success = success;
        this.logStatus = logStatus;
        this.createdAt = LocalDateTime.now();

        this.log = logBuilder(logStatus, message);
        this.stackTrace = stackTrace;
        
        this.data = data;
    }

    // SUCCESS
    public static <T> Universal_DTO<T> success(String message) {
        return new Universal_DTO(true, null, message, null, null);
    }

    public static <T> Universal_DTO<T> success(LogStatus logStatus, String message) {
        return new Universal_DTO<T>(true, logStatus, message, null, null);
    }

    public static <T> Universal_DTO<T> success(String message, T data) {
        return new Universal_DTO(true, null, message, null, data);
    }
    
    public static <T> Universal_DTO<T> success(LogStatus logStatus, String message, T data) {
        return new Universal_DTO<T>(true, logStatus, message, null, data);
    }

    public static <T> Universal_DTO<T> success(T data) {
        return new Universal_DTO<>(true, null, null, null,  data);
    }

    // ERROR
    public static <T> Universal_DTO<T> error(String message) {
        return new Universal_DTO<T>(false, null, message, null, null);
    }   

    public static <T> Universal_DTO<T> error(LogStatus logStatus, String message) {
        return new Universal_DTO<T>(false, logStatus, message, null, null);
    }

    public static <T> Universal_DTO<T> error(String message, T data) {
        return new Universal_DTO<T>(false, null, message, null, data);
    }

    public static <T> Universal_DTO<T> error(LogStatus logStatus, String message, T data) {
        return new Universal_DTO<T>(false, logStatus, message, null, data);
    }

    public static <T> Universal_DTO<T> error(LogStatus logStatus, String message, Exception exception) {
        return new Universal_DTO(false, logStatus, message, parseStackTrace(exception), null);
    }

    // GETTERS
    public Boolean getSuccess() { return this.success; }
    public LogStatus getLogStatus() { return this.logStatus; }
    public LocalDateTime getCreatedAt() { return this.createdAt; } 

    public String getLog() { return this.log; }
    public String getStackTrace() { return this.stackTrace; }
    public T getData() { return this.data; }
    
    // TOOLS
    private static String parseStackTrace(Exception e) {
        if (e == null)
            return null;
    
        StackTraceElement origin = e.getStackTrace()[0];
    
        String main = "[" + e.getClass().getSimpleName() + "] " + e.getMessage() + " | "
            + origin.getClassName() + "." + origin.getMethodName()
            + "(" + origin.getFileName() + ":" + origin.getLineNumber() + ")";
    
        Throwable cause = e.getCause();
        if (cause == null)
            return main;
    
        StackTraceElement causeOrigin = cause.getStackTrace()[0];
        String causeLine = " | Caused by: [" + cause.getClass().getSimpleName() + "] " + cause.getMessage() + " "
            + causeOrigin.getClassName() + "." + causeOrigin.getMethodName()
            + "(" + causeOrigin.getFileName() + ":" + causeOrigin.getLineNumber() + ")";
    
        return main + causeLine;  
    }

    private String paintMessage(LogStatus logStatus, String message) {
        String result = new String();
        
        if (logStatus == null)
            result = RESET + "[UNSET]    ";
        else {
            switch (logStatus) {    
                case WARNING:
                    result = YELLOW + "[WARNING]  ";
                    break;
                case ERROR:
                    result = RED + "[ERROR]    ";
                    break;
                case EXCEPTION:
                    result = RED + "[EXCEPTION]";
                    break;
                default:
                    result = GREEN + "[INFO]     ";    
                }
        }
        
        result += "\t";

        if (message == null)
            result += "-";
        else
            result += message;

        return result += RESET;
    }

    private String logBuilder(LogStatus logStatus, String message) {
        
        String date = createdAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        String time = createdAt.format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS"));
        
        String buildedMessage = paintMessage(logStatus, "[" + date + "] [" + time + "]\t" + message + " ");
        return buildedMessage;
    }

}
