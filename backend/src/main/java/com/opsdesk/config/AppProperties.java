package com.opsdesk.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Externalised application properties. Read from `app.*` keys.
 */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    /** Origins allowed to call this API. */
    private List<String> allowedOrigins = List.of("http://localhost:5173");

    /** Whether the session cookie should set the Secure flag. */
    private boolean cookieSecure = false;

    /** Session timeout in minutes. */
    private int sessionTimeoutMin = 60;


    public List<String> getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }

    public boolean isCookieSecure() { return cookieSecure; }
    public void setCookieSecure(boolean cookieSecure) { this.cookieSecure = cookieSecure; }

    public int getSessionTimeoutMin() { return sessionTimeoutMin; }
    public void setSessionTimeoutMin(int sessionTimeoutMin) { this.sessionTimeoutMin = sessionTimeoutMin; }

}
