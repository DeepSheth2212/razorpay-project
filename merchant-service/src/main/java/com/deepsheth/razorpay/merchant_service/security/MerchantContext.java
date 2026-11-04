package com.deepsheth.razorpay.merchant_service.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.RequestScope;

import java.util.UUID;

@Component
@Getter
@Setter
@RequestScope(proxyMode = ScopedProxyMode.TARGET_CLASS) //this proxy is needed since we are trying to make this Bean request scoped but this bean in injected in Singleton scope classes. and in such scenarios if we don't use this proxy and just provide @RequestScope the scope of this Bean will be treated as singleton no matter we defined it as a @Request scoped. This is caveat you can learn about this if not understood.
public class MerchantContext {
    private UUID merchantId;
    private String keyId;
}
