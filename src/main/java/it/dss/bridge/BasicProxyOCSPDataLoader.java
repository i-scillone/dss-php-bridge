package it.dss.bridge;

import eu.europa.esig.dss.service.http.commons.OCSPDataLoader;
import org.apache.hc.client5.http.auth.StandardAuthScheme;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;

import java.util.Collections;

public class BasicProxyOCSPDataLoader extends OCSPDataLoader {

    @Override
    protected RequestConfig.Builder getRequestConfigBuilder() {
        return super.getRequestConfigBuilder()
                .setProxyPreferredAuthSchemes(
                    Collections.singletonList(StandardAuthScheme.BASIC));
    }

    @Override
    protected synchronized HttpClientBuilder getHttpClientBuilder(final String url) {
        return super.getHttpClientBuilder(url)
                .setUserAgent(BasicProxyDataLoader.USER_AGENT);
    }
}
