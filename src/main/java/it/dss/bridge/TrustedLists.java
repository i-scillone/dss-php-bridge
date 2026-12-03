package it.dss.bridge;

import eu.europa.esig.dss.service.http.commons.FileCacheDataLoader;
import eu.europa.esig.dss.service.http.proxy.ProxyConfig;
import eu.europa.esig.dss.spi.client.http.IgnoreDataLoader;
import eu.europa.esig.dss.spi.tsl.TrustedListsCertificateSource;
import eu.europa.esig.dss.spi.x509.KeyStoreCertificateSource;
import eu.europa.esig.dss.tsl.function.OfficialJournalSchemeInformationURI;
import eu.europa.esig.dss.tsl.function.TLPredicateFactory;
import eu.europa.esig.dss.tsl.job.TLValidationJob;
import eu.europa.esig.dss.tsl.source.LOTLSource;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Executors;

public final class TrustedLists {

    private static final long REFRESH_MS = 24L * 3600 * 1000;

    private TrustedLists() { }

    public static TrustedListsCertificateSource load(File baseDir,
            ProxyConfig proxyConfig) throws IOException {

        File cacheDir = new File(baseDir, "tsl-cache");
        cacheDir.mkdirs();

        File keystore = new File(baseDir, "oj-keystore.p12");
        if (!keystore.isFile()) {
            throw new IOException("Keystore LOTL non trovato: " + keystore);
        }

        BasicProxyDataLoader http = new BasicProxyDataLoader();
        http.setProxyConfig(proxyConfig);

        FileCacheDataLoader online = new FileCacheDataLoader();
        online.setCacheExpirationTime(0);
        online.setDataLoader(http);
        online.setFileCacheDirectory(cacheDir);

        FileCacheDataLoader offline = new FileCacheDataLoader();
        offline.setCacheExpirationTime(-1);
        offline.setDataLoader(new IgnoreDataLoader());
        offline.setFileCacheDirectory(cacheDir);

        LOTLSource lotl = new LOTLSource();
        lotl.setUrl("https://ec.europa.eu/tools/lotl/eu-lotl.xml");
        lotl.setCertificateSource(new KeyStoreCertificateSource(
                keystore, "PKCS12", "dss-password".toCharArray()));
        lotl.setPivotSupport(true);
        lotl.setLotlPredicate(TLPredicateFactory.createEULOTLPredicate());
        lotl.setTlPredicate(TLPredicateFactory.createEUTLPredicate());
	/* 
	 Per velocizzare sostituire la riga precedente con questa
	 lotl.setTlPredicate(TLPredicateFactory.createEUTLCountryCodePredicate("IT"));
	*/
        lotl.setSigningCertificatesAnnouncementPredicate(
                new OfficialJournalSchemeInformationURI(
                "https://eur-lex.europa.eu/legal-content/EN/TXT/?uri=uriserv:OJ.C_.2019.276.01.0001.01.ENG"));

        TrustedListsCertificateSource tlSource =
                new TrustedListsCertificateSource();

        TLValidationJob job = new TLValidationJob();
        // thread daemon: altrimenti la JVM resta attiva ~60 s a fine lavoro
        job.setExecutorService(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        }));
        job.setTrustedListCertificateSource(tlSource);
        job.setListOfTrustedListSources(lotl);
        job.setOfflineDataLoader(offline);
        job.setOnlineDataLoader(online);

        File marker = new File(cacheDir, ".last-refresh");
        boolean stale = !marker.isFile()
                || System.currentTimeMillis() - marker.lastModified() > REFRESH_MS;

        if (stale) {
            job.onlineRefresh();
            if (tlSource.getNumberOfCertificates() > 0) {
                if (!marker.createNewFile()) {
                    marker.setLastModified(System.currentTimeMillis());
                }
            }
        } else {
            job.offlineRefresh();
        }

        return tlSource;
    }
}
