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
        Proxy route = firstRoute(selector, target);
        if (route != null && route.type() != Proxy.Type.DIRECT) {
            return fromRoute(route);
        }
        // A direct route with an explicit JVM proxy may be a deliberate nonProxyHosts bypass.
        if (explicitProxyHost != null && !explicitProxyHost.isBlank()
                || bypasses(target, setting(environment, "no_proxy"))) {
            return null;
        }
        return fromEnvironment(environment);
    }

    private static Proxy firstRoute(ProxySelector selector, URI target) {
        if (selector == null) {
            return null;
        }
        try {
            List<Proxy> proxies = selector.select(target);
            return proxies == null || proxies.isEmpty() ? null : proxies.getFirst();
        } catch (RuntimeException _) {
            // A custom or unavailable system selector must not prevent environment detection.
            return null;
        }
    }

    private static DetectedProxy fromRoute(Proxy route) {
        if (route.type() == Proxy.Type.HTTP && route.address() instanceof InetSocketAddress address) {
            return valid(address.getHostString(), address.getPort());
        }
        return null;
    }

    private static DetectedProxy fromEnvironment(Map<String, String> environment) {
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
            int port = uri.getPort() == -1 ? 80 : uri.getPort();
            return isPlainHttpProxy(uri) ? valid(uri.getHost(), port) : null;
        } catch (IllegalArgumentException _) {
            return null;
        }
    }

    // The application's proxy fields represent a plaintext HTTP proxy, not SOCKS
    // or an HTTPS connection to the proxy itself. User-info is never imported.
    private static boolean isPlainHttpProxy(URI uri) {
        String path = uri.getPath();
        return "http".equalsIgnoreCase(uri.getScheme()) && uri.getRawQuery() == null && uri.getRawFragment() == null
                && (path == null || path.isEmpty() || "/".equals(path));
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
            if (covers(item.trim().toLowerCase(Locale.ROOT), host, targetPort)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a no_proxy item, "*" or a domain with an optional port, covers the host. */
    private static boolean covers(String item, String host, int port) {
        if ("*".equals(item)) {
            return true;
        }
        String domain = item;
        int colon = domain.lastIndexOf(':');
        if (colon >= 0) {
            if (!domain.substring(colon + 1).equals(String.valueOf(port))) {
                return false;
            }
            domain = domain.substring(0, colon);
        }
        if (domain.startsWith(".")) {
            domain = domain.substring(1);
        }
        return !domain.isEmpty() && (host.equals(domain) || host.endsWith("." + domain));
    }
}
