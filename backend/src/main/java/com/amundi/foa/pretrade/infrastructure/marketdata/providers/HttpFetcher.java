package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import java.net.URI;
import java.util.Map;

/**
 * Fetches a text body over HTTPS. Throws a ProviderException with reason QUOTA on HTTP 429 and UNAVAILABLE on other
 * failures; returns null when the resource does not exist or access is refused (HTTP 403, 404).
 */
public interface HttpFetcher {

    String get(URI uri, Map<String, String> headers);
}
