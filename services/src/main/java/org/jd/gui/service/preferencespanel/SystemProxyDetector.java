package org.jd.gui.service.preferencespanel;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds an HTTP proxy for Maven Central without changing the JVM's proxy selector. */
final class SystemProxyDetector {
    static final URI MAVEN_CENTRAL = URI.create("https://search.maven.org");

    record DetectedProxy(String host, int port) {}

    private SystemProxyDetector() {}

    static DetectedProxy detect() {
        return detect(ProxySelector.getDefault(), System.getenv(),
                System.getProperty("https.proxyHost"), MAVEN_CENTRAL);
    }

    static DetectedProxy detect(ProxySelector selector, Map<String, String> environment,
                                String explicitProxyHost, URI target) {
        // Explicit JVM and desktop proxy settings are interpreted by the JDK.
        // Respect the first route: a DIRECT or SOCKS route is not an HTTP proxy.
        if (selector != null) {
            try {
                List<Proxy> proxies = selector.select(target);
                if (proxies != null && !proxies.isEmpty()) {
                    Proxy proxy = proxies.getFirst();
                    if (proxy.type() == Proxy.Type.HTTP && proxy.address() instanceof InetSocketAddress address) {
                        return valid(address.getHostString(), address.getPort());
                    }
                    if (proxy.type() != Proxy.Type.DIRECT) {
                        return null;
                    }
                }
            } catch (RuntimeException _) {
                // A custom or unavailable system selector must not prevent environment detection.
            }
        }
        // A direct route with an explicit JVM proxy may be a deliberate nonProxyHosts bypass.
        if (explicitProxyHost != null && !explicitProxyHost.isBlank()) {
            return null;
        }
        if (bypasses(target, setting(environment, "no_proxy"))) {
            return null;
        }
        String value = setting(environment, "https_proxy");
        if (value == null) {
            value = setting(environment, "all_proxy");
        }
        if (value == null) {
            return null;
        }
        try {
            // Common environment syntax includes both http://host:port and host:port.
            URI uri = URI.create(value.contains("://") ? value : "http://" + value);
            // The application's proxy fields represent a plaintext HTTP proxy, not SOCKS
            // or an HTTPS connection to the proxy itself. User-info is never imported.
            if (!"http".equalsIgnoreCase(uri.getScheme()) || uri.getRawQuery() != null
                    || uri.getRawFragment() != null
                    || (uri.getPath() != null && !uri.getPath().isEmpty() && !"/".equals(uri.getPath()))) {
                return null;
            }
            return valid(uri.getHost(), uri.getPort() == -1 ? 80 : uri.getPort());
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    private static DetectedProxy valid(String host, int port) {
        // Match the existing preference field's DNS/IPv4 syntax.
        return host != null && host.length() <= 253 && host.matches("[a-zA-Z0-9._-]+")
                && port >= 1 && port <= 65535 ? new DetectedProxy(host, port) : null;
    }

    private static String setting(Map<String, String> environment, String name) {
        String value = environment.get(name);
        if (value == null || value.isBlank()) {
            value = environment.get(name.toUpperCase(Locale.ROOT));
        }
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean bypasses(URI target, String noProxy) {
        if (noProxy == null) {
            return false;
        }
        String host = target.getHost().toLowerCase(Locale.ROOT);
        int targetPort = target.getPort() == -1 ? 443 : target.getPort();
        for (String item : noProxy.split(",")) {
            String domain = item.trim().toLowerCase(Locale.ROOT);
            if ("*".equals(domain)) {
                return true;
            }
            int colon = domain.lastIndexOf(':');
            if (colon >= 0) {
                try {
                    if (Integer.parseInt(domain.substring(colon + 1)) != targetPort) {
                        continue;
                    }
                    domain = domain.substring(0, colon);
                } catch (NumberFormatException _) {
                    continue;
                }
            }
            if (domain.startsWith(".")) {
                domain = domain.substring(1);
            }
            if (!domain.isEmpty() && (host.equals(domain) || host.endsWith("." + domain))) {
                return true;
            }
        }
        return false;
    }
}
