package com.nabdh.client.operator;

import javax.net.SocketFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

/**
 * Client side of the TLS-protected operators' room. The client only trusts the certificate found
 * in the bundled truststore (certificate pinning), so a man in the middle cannot impersonate the server.
 * TLS is on by default; -Dnabdh.tls=false switches both sides back to plain TCP (useful with telnet).
 */
public final class TlsSupport {

    private static final String TRUSTSTORE_RESOURCE = "/nabdh-truststore.p12";

    private TlsSupport() { }

    public static boolean isEnabled() {
        return Boolean.parseBoolean(System.getProperty("nabdh.tls", "true"));
    }

    /** TLS socket factory when TLS is enabled, plain sockets otherwise. */
    public static SocketFactory defaultFactory() {
        if (!isEnabled()) {
            return SocketFactory.getDefault();
        }
        try {
            return trustingFactory();
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Cannot initialise TLS: " + e.getMessage(), e);
        }
    }

    private static SocketFactory trustingFactory() throws IOException, GeneralSecurityException {
        char[] password = System.getProperty("nabdh.tls.password", "nabdh-demo").toCharArray();
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = TlsSupport.class.getResourceAsStream(TRUSTSTORE_RESOURCE)) {
            if (in == null) {
                throw new IOException(TRUSTSTORE_RESOURCE + " not found on the classpath");
            }
            trustStore.load(in, password);
        }
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trustStore);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, tmf.getTrustManagers(), null);
        return context.getSocketFactory();
    }
}
