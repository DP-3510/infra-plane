package com.bridge.configs.modules;

import com.bridge.configs.AppConfig;
import com.bridge.configs.secrets.Secrets;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.Ssl;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SSLConfig implements WebServerFactoryCustomizer<TomcatServletWebServerFactory> {

    @Override
    public void customize(TomcatServletWebServerFactory factory) {
        Ssl ssl = new Ssl();

        ssl.setEnabled(AppConfig.SSL_ENABLED);

        if (AppConfig.SSL_ENABLED) {
            ssl.setKeyStore(AppConfig.KEY_STORE_PATH);
            ssl.setTrustStore(AppConfig.TRUST_STORE_PATH);

            ssl.setKeyStorePassword(new String(Secrets.getKEY_STORE_PWD()));
            ssl.setTrustStorePassword(new String(Secrets.getTRUST_STORE_PWD()));

            ssl.setKeyStoreType(AppConfig.KEY_STORE_TYPE);
            ssl.setTrustStoreType(AppConfig.TRUST_STORE_TYPE);

            ssl.setKeyAlias(AppConfig.KEY_STORE_ALIAS);
            factory.setSsl(ssl);

            factory.setPort(AppConfig.PORT);
        }
        else {
            factory.setPort(AppConfig.PORT);
        }
    }
}
