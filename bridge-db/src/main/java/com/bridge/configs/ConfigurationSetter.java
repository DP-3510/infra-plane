package com.bridge.configs;

import com.bridge.dto.Universal_DTO;
import com.bridge.dto.Universal_DTO.LogStatus;
import com.bridge.tools.CallerUtil;
import com.bridge.configs.secrets.Secrets;

import javax.net.ssl.*;
import java.io.FileInputStream;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Version;
import java.security.KeyStore;
import java.time.Duration;

public class ConfigurationSetter {
    private static void http() {
        try {
            AppConfig.HTTP_CLIENT = HttpClient.newBuilder()
                .version(Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(AppConfig.CONNECTION_TIMEOUT_S))
            .build();
        }
        catch(Exception e) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION, "Failed to set up http configurations." + CallerUtil.getCaller(), e);
            System.out.print(exceptionMessage.getData() + exceptionMessage.getStackTrace());
        }
    }

    private static Universal_DTO validateHttp() {
        if (AppConfig.HTTP_CLIENT == null) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION, "Variable [AppConfig.HTTP_CLIENT] is null.");    
            throw new IllegalStateException(exceptionMessage.getLog());
        }
        return Universal_DTO.success(LogStatus.INFO, "Configurations [http] are set.");
    }

    private static void ssl() {
        try {
            KeyStore trustStore = KeyStore.getInstance(AppConfig.TRUST_STORE_TYPE);
            try (FileInputStream fis = new FileInputStream(AppConfig.TRUST_STORE_PATH)) {
                trustStore.load(fis, Secrets.getTRUST_STORE_PWD());
            }
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init(trustStore);

            KeyManager[] keyManagers = null;
            if (AppConfig.mTLS_ENABLED) {
                KeyStore keyStore = KeyStore.getInstance(AppConfig.KEY_STORE_TYPE);
                try (FileInputStream fis = new FileInputStream(AppConfig.KEY_STORE_PATH)) {
                    keyStore.load(fis, Secrets.getKEY_STORE_PWD());
                }
                KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
                kmf.init(keyStore, Secrets.getKEY_STORE_PWD());
                keyManagers = kmf.getKeyManagers();
            }

            // SSL conext
            AppConfig.SSL_CONTEXT = SSLContext.getInstance(AppConfig.SSL_CONTEXT_NAME);
            AppConfig.SSL_CONTEXT.init(keyManagers, tmf.getTrustManagers(), null);

            // SSL params
            AppConfig.SSL_PARAMETERS = new SSLParameters();
            AppConfig.SSL_PARAMETERS.setProtocols(new String[]{AppConfig.TLS_VERSION});

            // HTTP client + SSL configurations (rebuild in case of SSL_ENABLED).
            AppConfig.HTTP_CLIENT = HttpClient.newBuilder()
                .version(Version.HTTP_2)
                .connectTimeout(Duration.ofSeconds(AppConfig.CONNECTION_TIMEOUT_S))
                .sslContext(AppConfig.SSL_CONTEXT)
                .sslParameters(AppConfig.SSL_PARAMETERS)
            .build();
        } catch (Exception e) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION, "Failed to set up ssl configurations." + CallerUtil.getCaller(), e);
            System.out.println(exceptionMessage.getLog() + exceptionMessage.getStackTrace());
        }
    }
    
    private static Universal_DTO validateSsl() {
        if (AppConfig.SSL_CONTEXT == null) {
            Universal_DTO exceptionMessage = 
            Universal_DTO.error(LogStatus.EXCEPTION,"Variable [AppConfig.SSL_CONTEXT] is null.");
            throw new IllegalStateException(exceptionMessage.getLog());
        }
        if (AppConfig.SSL_PARAMETERS == null) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION,"Variable [AppConfig.SSL_PARAMETERS] is null.");
            throw new IllegalStateException(exceptionMessage.getLog());
        }
        if (AppConfig.HTTP_CLIENT == null) {
            Universal_DTO exceptionMessage = Universal_DTO.error(LogStatus.EXCEPTION,"Variable [AppConfig.HTTP_CLIENT] is null.");
            throw new IllegalStateException(exceptionMessage.getLog());
        }
        return Universal_DTO.success(LogStatus.INFO, "Configurations [ssl] are set.");
    }

    public static void set() {
        http();
        validateHttp();
        
        if (AppConfig.SSL_ENABLED) {
            ssl();
            validateSsl();
        }
    }
}
