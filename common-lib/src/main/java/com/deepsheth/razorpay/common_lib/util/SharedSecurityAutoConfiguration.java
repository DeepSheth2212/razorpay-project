package com.deepsheth.razorpay.common_lib.util;

import com.deepsheth.razorpay.common_lib.config.AesEncryptionConfig;
import com.deepsheth.razorpay.common_lib.context.MerchantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.security.crypto.encrypt.BytesEncryptor;
import org.springframework.web.context.annotation.RequestScope;

@AutoConfiguration
public class SharedSecurityAutoConfiguration {

    @Bean
    public SignerUtil signerUtil() {
        return new SignerUtil();
    }

    @Bean
    @ConditionalOnProperty(name = "vault.master-key")
    public BytesEncryptor masterKeyEncryptor(@Value("${vault.master-key}") String masterKey) {
        return new AesEncryptionConfig().masterKeyEncryptor(masterKey);
    }

    @Bean
    @ConditionalOnProperty(name = "webhook.secret-encryption-key")
    public BytesEncryptor webhookSecretEncryptor(@Value("${webhook.secret-encryption-key}") String encryptionKey) {
        return new AesEncryptionConfig().masterKeyEncryptor(encryptionKey);
    }

    @Bean
    @RequestScope(proxyMode = ScopedProxyMode.TARGET_CLASS) //this proxy is needed since we are trying to make this Bean request scoped but this bean in injected in Singleton scope classes. and in such scenarios if we don't use this proxy and just provide @RequestScope the scope of this Bean will be treated as singleton no matter we defined it as a @Request scoped. This is caveat you can learn about this if not understood.
    public MerchantContext merchantContext() {
        return new MerchantContext();
    }
}
