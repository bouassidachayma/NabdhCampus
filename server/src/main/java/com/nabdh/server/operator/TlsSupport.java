package com.nabdh.server.operator;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocketFactory;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;

/**
 * TLS for the operators' room. Loads the server certificate and private key from the PKCS12
 * keystore bundled in the jar (a self-signed DEMO certificate, see scripts/generate-keystores).
 * The password can be changed with -Dnabdh.tls.password=...
 */
public final class TlsSupport {

    static final String KEYSTORE_RESOURCE = "/nabdh-keystore.p12";

    private TlsSupport() { }

    public static SSLServerSocketFactory serverSocketFactory() throws IOException, GeneralSecurityException {
        char[] password = System.getProperty("nabdh.tls.password", "nabdh-demo").toCharArray();
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = TlsSupport.class.getResourceAsStream(KEYSTORE_RESOURCE)) {
            if (in == null) {
                throw new IOException(KEYSTORE_RESOURCE + " not found on the classpath");
            }
            keyStore.load(in, password);
        }
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(keyStore, password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(kmf.getKeyManagers(), null, null);
        return context.getServerSocketFactory();
    }
}
