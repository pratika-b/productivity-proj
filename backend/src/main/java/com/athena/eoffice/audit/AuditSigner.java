package com.athena.eoffice.audit;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Ed25519 signing of audit checkpoints. The private key is read from {@code app.audit.signing-key} ("<base64 PKCS#8>:<base64 X.509 public>", e.g.
 * from a secret store) or from {@code app.audit.key-file}; if neither exists a key is generated and, when a key file is
 * configured, written there with owner-only permissions. With no key configured at all the key is ephemeral (dev/test):
 * checkpoints then cannot be verified after a restart, and the log says so.
 *
 * <p>Honest limit: the application holds this key, so someone who controls the application host can sign a forged
 * checkpoint. The scheme protects against an attacker who can write the database but not the key (and against the
 * database owner rewriting history after a checkpoint was exported/anchored elsewhere).
 */
@Component
public class AuditSigner {
    private static final Logger log = LoggerFactory.getLogger(AuditSigner.class);

    @Value("${app.audit.signing-key:}") private String keyB64;
    @Value("${app.audit.key-file:}") private String keyFile;

    private KeyPair pair;

    @PostConstruct
    void init() throws Exception {
        KeyFactory kf = KeyFactory.getInstance("Ed25519");
        if (!keyB64.isBlank()) {
            pair = parse(kf, keyB64.trim());
        } else if (!keyFile.isBlank() && Files.exists(Path.of(keyFile))) {
            pair = parse(kf, Files.readString(Path.of(keyFile)).trim());
        } else {
            pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            if (!keyFile.isBlank()) {
                Path p = Path.of(keyFile);
                if (p.getParent() != null) Files.createDirectories(p.getParent());
                Files.writeString(p, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()) + ":"
                        + Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()), StandardCharsets.UTF_8);
                try { Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rw-------")); } catch (UnsupportedOperationException ignored) { }
                log.info("Generated audit signing key at {}", keyFile);
            } else {
                log.warn("No app.audit.signing-key / key-file configured: using an EPHEMERAL audit signing key (checkpoints will not verify after restart)");
            }
        }
    }

    /** Key material format: base64(PKCS#8 private) + ":" + base64(X.509 public). */
    private static KeyPair parse(KeyFactory kf, String material) throws Exception {
        String[] parts = material.split(":");
        if (parts.length != 2) throw new IllegalStateException("audit signing key must be '<base64 pkcs8>:<base64 x509 public>'");
        return new KeyPair(kf.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(parts[1]))),
                kf.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(parts[0]))));
    }

    public String publicKeyBase64() { return Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()); }

    public String keyId() { return keyId(publicKeyBase64()); }

    public static String keyId(String publicKeyB64) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Base64.getDecoder().decode(publicKeyB64))).substring(0, 16);
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    public static String message(long seq, String headHash, long createdAtMillis, String keyId) {
        return "athena-audit-checkpoint-v1|" + seq + "|" + headHash + "|" + createdAtMillis + "|" + keyId;
    }

    public String sign(String message) {
        try {
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(pair.getPrivate());
            s.update(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(s.sign());
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    public static boolean verify(String publicKeyB64, String message, String signatureB64) {
        try {
            PublicKey pub = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyB64)));
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(pub);
            s.update(message.getBytes(StandardCharsets.UTF_8));
            return s.verify(Base64.getDecoder().decode(signatureB64));
        } catch (GeneralSecurityException | IllegalArgumentException e) { return false; }
    }
}
