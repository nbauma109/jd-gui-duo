package org.jd.gui.service.preferencespanel;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.jd.gui.service.preferencespanel.SystemProxyDetector.MAVEN_CENTRAL;

class SystemProxyDetectorTest {

    private static ProxySelector selector(Proxy... routes) {
        return new ProxySelector() {
            @Override
            public List<Proxy> select(URI uri) {
                assertThat(uri).isEqualTo(MAVEN_CENTRAL);
                return List.of(routes);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress address, IOException failure) {
                throw new AssertionError("Detection must not connect to a proxy");
            }
        };
    }

    private static SystemProxyDetector.DetectedProxy detect(ProxySelector selector, Map<String, String> env) {
        return SystemProxyDetector.detect(selector, env, null, MAVEN_CENTRAL);
    }

    @Test
    void usesTheJdkSelectorBeforeEnvironment() {
        Proxy system = new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("system.example", 3128));
        assertThat(detect(selector(system, Proxy.NO_PROXY), Map.of("HTTPS_PROXY", "http://env.example:8080")))
                .isEqualTo(new SystemProxyDetector.DetectedProxy("system.example", 3128));
    }

    @Test
    void detectsEnvironmentProxyWithoutImportingCredentials() {
        assertThat(detect(selector(Proxy.NO_PROXY), Map.of("HTTPS_PROXY", "http://user:pass@proxy.example:8080")))
                .isEqualTo(new SystemProxyDetector.DetectedProxy("proxy.example", 8080));
        assertThat(detect(null, Map.of("https_proxy", "proxy.example:3128", "HTTPS_PROXY", "other.example:80")))
                .isEqualTo(new SystemProxyDetector.DetectedProxy("proxy.example", 3128));
        assertThat(detect(null, Map.of("ALL_PROXY", "http://proxy.example")))
                .isEqualTo(new SystemProxyDetector.DetectedProxy("proxy.example", 80));
    }

    @Test
    void respectsEnvironmentBypassDomainsAndPorts() {
        for (String bypass : List.of("*", ".maven.org", "search.maven.org:443", "elsewhere.example, maven.org")) {
            assertThat(detect(null, Map.of("HTTPS_PROXY", "proxy.example:3128", "NO_PROXY", bypass))).isNull();
        }
        for (String bypass : List.of("notmaven.org", "maven.org:80", "aven.org")) {
            assertThat(detect(null, Map.of("HTTPS_PROXY", "proxy.example:3128", "NO_PROXY", bypass))).isNotNull();
        }
    }

    @Test
    void respectsJvmBypassAndDoesNotConvertSocksOrDirectRoutesToHttp() {
        Proxy http = new Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("proxy.example", 3128));
        Proxy socks = new Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved("proxy.example", 1080));
        assertThat(SystemProxyDetector.detect(selector(Proxy.NO_PROXY),
                Map.of("HTTPS_PROXY", "env.example:80"), "jvm.example", MAVEN_CENTRAL)).isNull();
        assertThat(detect(selector(Proxy.NO_PROXY, http), Map.of())).isNull();
        assertThat(detect(selector(socks, http), Map.of())).isNull();
    }

    @Test
    void fallsBackToTheEnvironmentWhenTheSelectorGivesNoRoute() {
        Map<String, String> env = Map.of("https_proxy", " ", "HTTPS_PROXY", "http://proxy.example:8080/");
        var expected = new SystemProxyDetector.DetectedProxy("proxy.example", 8080);
        ProxySelector failing = new ProxySelector() {
            @Override
            public List<Proxy> select(URI uri) {
                throw new IllegalStateException("No system proxy support");
            }

            @Override
            public void connectFailed(URI uri, SocketAddress address, IOException failure) {
                throw new AssertionError("Detection must not connect to a proxy");
            }
        };

        assertThat(detect(failing, env)).isEqualTo(expected);
        assertThat(detect(selector(), env)).isEqualTo(expected);
        assertThat(SystemProxyDetector.detect(null, env, " ", URI.create("https://search.maven.org:8443")))
                .isEqualTo(expected);
    }

    @Test
    void detectingFromTheRunningSystemDoesNotFail() {
        assertThatCode(SystemProxyDetector::detect).doesNotThrowAnyException();
    }

    @Test
    void ignoresUnsupportedAndMalformedEnvironmentSettings() {
        for (String value : List.of("socks5://proxy.example:1080", "https://proxy.example:443",
                "http://proxy.example:0", "http://proxy.example:65536", "http://", "not a proxy",
                "http://proxy.example/pac", "http://proxy.example?query=1", "http://proxy.example#pac",
                "http://" + "a".repeat(254) + ":80")) {
            assertThat(detect(null, Map.of("HTTPS_PROXY", value))).isNull();
        }
        assertThat(detect(null, Map.of())).isNull();
    }
}
