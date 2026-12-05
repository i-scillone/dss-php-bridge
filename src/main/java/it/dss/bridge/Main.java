package it.dss.bridge;

import eu.europa.esig.dss.model.FileDocument;
import eu.europa.esig.dss.service.crl.OnlineCRLSource;
import eu.europa.esig.dss.service.http.commons.CommonsDataLoader;
import eu.europa.esig.dss.service.http.commons.OCSPDataLoader;
import eu.europa.esig.dss.service.http.proxy.ProxyConfig;
import eu.europa.esig.dss.service.http.proxy.ProxyProperties;
import eu.europa.esig.dss.service.ocsp.OnlineOCSPSource;
import eu.europa.esig.dss.spi.validation.CommonCertificateVerifier;
import eu.europa.esig.dss.spi.x509.aia.DefaultAIASource;
import eu.europa.esig.dss.validation.SignedDocumentValidator;
import eu.europa.esig.dss.validation.reports.Reports;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Authenticator;
import java.net.PasswordAuthentication;
import java.util.Properties;

public class Main {

    private static final String PROXY_FILE = "proxy.properties";

    private static String jsonEscape(String value) {
        if (value == null) {
            return "";
        }

        StringBuilder result = new StringBuilder();

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            switch (c) {
                case '"':  result.append("\\\""); break;
                case '\\': result.append("\\\\"); break;
                case '\n': result.append("\\n"); break;
                case '\r': result.append("\\r"); break;
                case '\t': result.append("\\t"); break;
                default:
                    if (c < 32) {
                        result.append(String.format("\\u%04x", (int) c));
                    } else {
                        result.append(c);
                    }
            }
        }

        return result.toString();
    }

    private static void outputError(String message) {
        System.out.println(
            "{\"status\":\"ERROR\",\"message\":\""
            + jsonEscape(message) + "\"}"
        );
    }

    /** Cerca proxy.properties nella directory di lavoro, poi accanto al jar. */
    private static File findProxyFile() {
        File f = new File(PROXY_FILE);
        if (f.isFile()) {
            return f;
        }
        try {
            File jar = new File(Main.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            File dir = jar.isDirectory() ? jar : jar.getParentFile();
            File alt = new File(dir, PROXY_FILE);
            if (alt.isFile()) {
                return alt;
            }
        } catch (Exception ignored) {
            // si ricade sull'errore sotto
        }
        return null;
    }

    private static Properties loadProxyProperties() throws IOException {
        File f = findProxyFile();
        if (f == null || !f.canRead()) {
            throw new IOException(
                "File " + PROXY_FILE + " non trovato o non leggibile.");
        }
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(f)) {
            p.load(in);
        }
        return p;
    }

    private static String trimmed(Properties p, String key) {
        String v = p.getProperty(key);
        return (v == null || v.trim().isEmpty()) ? null : v.trim();
    }

    /** Costruisce la configurazione proxy per DSS e imposta le proprietà JVM. */
    private static ProxyConfig buildProxyConfig(Properties p) {
        if ("false".equalsIgnoreCase(
                p.getProperty("proxy.enabled", "true").trim())) {
            return null;   // nessun proxy: connessione diretta
        }
        String host = trimmed(p, "proxy.host");
        String portStr = trimmed(p, "proxy.port");
        final String user = trimmed(p, "proxy.user");
        final String password = p.getProperty("proxy.password", "");
        String nonProxy = trimmed(p, "proxy.nonProxyHosts");

        if (host == null || portStr == null) {
            throw new IllegalArgumentException(
                "proxy.host e proxy.port sono obbligatori in "
                + PROXY_FILE + ".");
        }

        int port = Integer.parseInt(portStr);

        // Proprietà di sistema JVM (altre connessioni java.net)
        System.setProperty("http.proxyHost", host);
        System.setProperty("http.proxyPort", portStr);
        System.setProperty("https.proxyHost", host);
        System.setProperty("https.proxyPort", portStr);
        if (nonProxy != null) {
            System.setProperty("http.nonProxyHosts", nonProxy);
        }

        if (user != null) {
            // Necessario anche per l'autenticazione sui proxy HTTPS (CONNECT)
            System.setProperty(
                "jdk.http.auth.tunneling.disabledSchemes", "");
            Authenticator.setDefault(new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    if (getRequestorType() == RequestorType.PROXY) {
                        return new PasswordAuthentication(
                            user, password.toCharArray());
                    }
                    return null;
                }
            });
        }

        // Configurazione per i data loader DSS (HTTP e HTTPS)
        ProxyProperties props = new ProxyProperties();
        props.setHost(host);
        props.setPort(port);
        if (user != null) {
            props.setUser(user);
            props.setPassword(password.toCharArray());
        }

        ProxyConfig config = new ProxyConfig();
        config.setHttpProperties(props);
        config.setHttpsProperties(props);
        return config;
    }

    public static void main(String[] args) {

        if (args.length != 1) {
            outputError("Specificare il percorso del documento.");
            System.exit(2);
        }

        File file = new File(args[0]);

        if (!file.isFile() || !file.canRead()) {
            outputError("File inesistente o non leggibile.");
            System.exit(2);
        }

        try {
            // Lettura configurazione proxy
            ProxyConfig proxyConfig = buildProxyConfig(loadProxyProperties());

            // Data loader con proxy
            CommonsDataLoader crlLoader = new BasicProxyDataLoader();
            crlLoader.setProxyConfig(proxyConfig);

	    OCSPDataLoader ocspLoader = new BasicProxyOCSPDataLoader();
            ocspLoader.setProxyConfig(proxyConfig);

	    CommonsDataLoader aiaLoader = new BasicProxyDataLoader();
            aiaLoader.setProxyConfig(proxyConfig);

            // Configurazione del verificatore dei certificati
            CommonCertificateVerifier verifier =
                new CommonCertificateVerifier();

            OnlineCRLSource crlSource = new OnlineCRLSource();
            crlSource.setDataLoader(crlLoader);

            OnlineOCSPSource ocspSource = new OnlineOCSPSource();
            ocspSource.setDataLoader(ocspLoader);

            verifier.setCrlSource(crlSource);
            verifier.setOcspSource(ocspSource);
            verifier.setAIASource(new DefaultAIASource(aiaLoader));

	    File baseDir = findProxyFile().getAbsoluteFile().getParentFile();
            verifier.setTrustedCertSources(TrustedLists.load(baseDir, proxyConfig));

            // Riconoscimento automatico del formato
            SignedDocumentValidator validator =
                SignedDocumentValidator.fromDocument(
                    new FileDocument(file)
                );

            validator.setCertificateVerifier(verifier);

            // Validazione DSS
            Reports reports = validator.validateDocument();

            // Restituzione dei report originali DSS
            String json =
                "{"
                + "\"status\":\"COMPLETED\","
                + "\"file\":\"" + jsonEscape(file.getName()) + "\","
                + "\"simpleReport\":\""
                    + jsonEscape(reports.getXmlSimpleReport()) + "\","
                + "\"detailedReport\":\""
                    + jsonEscape(reports.getXmlDetailedReport()) + "\","
                + "\"diagnosticData\":\""
                    + jsonEscape(reports.getXmlDiagnosticData()) + "\""
                + "}";

            System.out.println(json);

        } catch (Exception e) {
            outputError(e.getClass().getName() + ": " + e.getMessage());
            System.exit(1);
        }
    }
}
