package com.bridge.configs.modules;

import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.Ssl;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Configuration;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.Secrets;

@Configuration
public class SSLConfig implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        Ssl ssl = new Ssl();

        ssl.setEnabled(AppConfig.SSL_ENABLED);

        if (AppConfig.SSL_ENABLED) {
            
            ssl.setKeyStore(AppConfig.KEY_STORE_PATH);
            ssl.setKeyStoreType(AppConfig.KEY_STORE_TYPE);
            ssl.setKeyAlias(AppConfig.KEY_STORE_ALIAS);
            ssl.setKeyStorePassword(new String(Secrets.getKEY_STORE_PWD()));
            
            ssl.setTrustStore(AppConfig.TRUST_STORE_PATH);
            ssl.setTrustStoreType(AppConfig.TRUST_STORE_TYPE);
            ssl.setTrustStorePassword(new String(Secrets.getTRUST_STORE_PWD()));
            
            if (AppConfig.mTLS_ENABLED) {
                ssl.setClientAuth(Ssl.ClientAuth.NEED);
            }

            factory.setSsl(ssl);
        }
        factory.setPort(AppConfig.PORT);
    }
}
