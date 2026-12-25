package com.desktopdoctor.remote;

import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;
import java.math.BigInteger;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.spec.ECGenParameterSpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Cryptographic building blocks for remote support.
 *
 * <h2>How the connection is secured</h2>
 * <ol>
 *   <li><b>Encryption:</b> TLS 1.3 only (AES-GCM / ChaCha20-Poly1305, forward-secret key exchange).
 *       Each side generates a brand-new EC P-256 key pair and self-signed certificate for every
 *       session; nothing long-lived is stored on disk.</li>
 *   <li><b>Authentication:</b> self-signed certificates prove nothing on their own, so the TLS trust
 *       manager accepts any certificate and authentication happens one layer up: the host shows a
 *       one-time 60-bit session code, which the host user passes to the technician by phone (or another
 *       channel). Each side then proves knowledge of the code with an HMAC that is bound to
 *       <em>both</em> TLS certificate fingerprints and to fresh nonces from both sides. A
 *       man-in-the-middle necessarily presents its own certificates on each leg, so the fingerprints the
 *       two real endpoints see differ and neither proof verifies. The technician proves first; the
 *       host only answers once that proof checks out, so a stranger probing the port learns nothing.</li>
 *   <li><b>Brute force:</b> the code has 60 bits of entropy and is stretched with PBKDF2 (310,000
 *       iterations), making offline guessing from a captured proof infeasible; the host rotates the
 *       code after a few failed attempts, making online guessing hopeless.</li>
 *   <li><b>Consent:</b> even a correctly authenticated technician gets nothing until the person at
 *       the host computer clicks "Zulassen" (see {@link RemoteHostService}).</li>
 * </ol>
 */
public final class SessionCrypto {

    public static final String PROTOCOL_ID = "DesktopDoctor-RemoteSupport-v1";
    public static final int DEFAULT_PORT = 47800;

    /** Crockford base32: no I, L, O, U -- avoids characters that are easy to confuse when read aloud. */
    private static final char[] CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final int CODE_LENGTH = 12; // 12 * 5 bits = 60 bits
    private static final int PBKDF2_ITERATIONS = 310_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private SessionCrypto() {
    }

    /** A fresh session code formatted for reading aloud, e.g. "7KQ2-M9XD-4TRA". */
    public static String generateSessionCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) {
            if (i > 0 && i % 4 == 0) {
                code.append('-');
            }
            code.append(CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)]);
        }
        return code.toString();
    }

    /** Accepts the code however it was typed: any case, with or without dashes/spaces, O for 0, I/L for 1. */
    public static String normalizeCode(String typed) {
        StringBuilder normalized = new StringBuilder();
        for (char c : typed.toUpperCase(Locale.ROOT).toCharArray()) {
            switch (c) {
                case 'O' -> normalized.append('0');
                case 'I', 'L' -> normalized.append('1');
                case '-', ' ', '\t' -> { }
                default -> normalized.append(c);
            }
        }
        return normalized.toString();
    }

    public static boolean isWellFormedCode(String typed) {
        String normalized = normalizeCode(typed);
        if (normalized.length() != CODE_LENGTH) {
            return false;
        }
        for (char c : normalized.toCharArray()) {
            if (new String(CODE_ALPHABET).indexOf(c) < 0) {
                return false;
            }
        }
        return true;
    }

    public static byte[] randomNonce() {
        byte[] nonce = new byte[32];
        RANDOM.nextBytes(nonce);
        return nonce;
    }

    /** A TLS 1.3 context with a freshly generated, throwaway key pair and certificate. */
    public static SSLContext createEphemeralTlsContext() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"), RANDOM);
        KeyPair keyPair = generator.generateKeyPair();
        X509Certificate certificate = selfSign(keyPair);

        char[] keystorePassword = new char[0];
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try {
            keyStore.load(null, null);
        } catch (java.io.IOException e) {
            throw new GeneralSecurityException(e);
        }
        keyStore.setKeyEntry("session", keyPair.getPrivate(), keystorePassword, new Certificate[]{certificate});

        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(keyStore, keystorePassword);

        SSLContext context = SSLContext.getInstance("TLSv1.3");
        context.init(kmf.getKeyManagers(), new TrustManager[]{new SessionCodeTrustManager()}, RANDOM);
        return context;
    }

    private static X509Certificate selfSign(KeyPair keyPair) throws GeneralSecurityException {
        try {
            X500Name name = new X500Name("CN=Desktop Doctor Remote Session");
            Instant now = Instant.now();
            X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                    name,
                    new BigInteger(127, RANDOM),
                    Date.from(now.minus(Duration.ofHours(1))),
                    Date.from(now.plus(Duration.ofDays(2))),
                    name,
                    keyPair.getPublic());
            ContentSigner signer = new JcaContentSignerBuilder("SHA256withECDSA").build(keyPair.getPrivate());
            return new JcaX509CertificateConverter().getCertificate(builder.build(signer));
        } catch (org.bouncycastle.operator.OperatorCreationException e) {
            throw new GeneralSecurityException(e);
        }
    }

    public static byte[] fingerprint(Certificate certificate) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
    }

    public static String formatFingerprint(byte[] fingerprint) {
        String hex = HexFormat.of().withUpperCase().formatHex(fingerprint, 0, 8);
        return String.join(":", hex.split("(?<=\\G.{4})"));
    }

    /**
     * Everything both sides must agree on for the proofs to match: protocol id, both certificate
     * fingerprints and both nonces, in a fixed host-then-technician order.
     */
    public static byte[] transcript(byte[] hostFingerprint, byte[] technicianFingerprint,
                                    byte[] hostNonce, byte[] technicianNonce) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.writeBytes(PROTOCOL_ID.getBytes(StandardCharsets.UTF_8));
        for (byte[] part : new byte[][]{hostFingerprint, technicianFingerprint, hostNonce, technicianNonce}) {
            out.write(part.length);
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    /** HMAC-SHA256 proof of knowing the session code, for the given role ("HOST" / "TECHNICIAN"). */
    public static byte[] proof(String sessionCode, String role, byte[] transcript) throws GeneralSecurityException {
        byte[] salt = MessageDigest.getInstance("SHA-256").digest(transcript);
        PBEKeySpec spec = new PBEKeySpec(normalizeCode(sessionCode).toCharArray(), salt, PBKDF2_ITERATIONS, 256);
        byte[] key;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        mac.update(role.getBytes(StandardCharsets.UTF_8));
        mac.update((byte) 0);
        return mac.doFinal(transcript);
    }

    /**
     * Accepts any certificate the peer presents, but insists that one IS presented. This is
     * deliberate and safe ONLY because {@link SecureConnection} refuses to exchange any data until
     * the session-code proofs (which are bound to these exact certificates) have been verified.
     */
    private static final class SessionCodeTrustManager extends X509ExtendedTrustManager {

        private static void requireCertificate(X509Certificate[] chain) throws CertificateException {
            if (chain == null || chain.length == 0) {
                throw new CertificateException("Peer presented no certificate");
            }
            chain[0].checkValidity();
        }

        @Override public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException { requireCertificate(chain); }
        @Override public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException { requireCertificate(chain); }
        @Override public void checkClientTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException { requireCertificate(chain); }
        @Override public void checkServerTrusted(X509Certificate[] chain, String authType, Socket socket) throws CertificateException { requireCertificate(chain); }
        @Override public void checkClientTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException { requireCertificate(chain); }
        @Override public void checkServerTrusted(X509Certificate[] chain, String authType, SSLEngine engine) throws CertificateException { requireCertificate(chain); }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }
}
