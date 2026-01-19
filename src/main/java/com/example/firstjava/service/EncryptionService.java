package com.example.firstjava.service;

import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.*;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

@Service
public class EncryptionService {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/CBC/PKCS5Padding";

    public EncryptionResult encrypt(byte[] content) throws Exception {
        KeyGenerator keyGen = KeyGenerator.getInstance(ALGORITHM);
        keyGen.init(256);
        SecretKey secretKey = keyGen.generateKey();
        byte[] key = secretKey.getEncoded();

        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, ivSpec);
        byte[] encrypted = cipher.doFinal(content);

        byte[] encryptedWithIv = new byte[iv.length + encrypted.length];
        System.arraycopy(iv, 0, encryptedWithIv, 0, iv.length);
        System.arraycopy(encrypted, 0, encryptedWithIv, iv.length, encrypted.length);

        String hash = bytesToHex(MessageDigest.getInstance("SHA-256").digest(encryptedWithIv));

        return new EncryptionResult(encryptedWithIv, hash, key);
    }

    public byte[] decrypt(byte[] encryptedWithIv, byte[] key) throws Exception {
        byte[] iv = new byte[16];
        System.arraycopy(encryptedWithIv, 0, iv, 0, 16);
        IvParameterSpec ivSpec = new IvParameterSpec(iv);

        byte[] encrypted = new byte[encryptedWithIv.length - 16];
        System.arraycopy(encryptedWithIv, 16, encrypted, 0, encrypted.length);

        SecretKeySpec secretKey = new SecretKeySpec(key, ALGORITHM);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);
        cipher.init(Cipher.DECRYPT_MODE, secretKey, ivSpec);

        return cipher.doFinal(encrypted);
    }

    // --- ECDH & Key Management ---

    public KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("EC");
        keyPairGenerator.initialize(new ECGenParameterSpec("secp384r1"));
        return keyPairGenerator.generateKeyPair();
    }

    public byte[] performECDH(byte[] privateKeyBytes, byte[] publicKeyBytes) throws Exception {
        KeyFactory keyFactory = KeyFactory.getInstance("EC");
        PrivateKey privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
        PublicKey publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(publicKeyBytes));

        KeyAgreement keyAgreement = KeyAgreement.getInstance("ECDH");
        keyAgreement.init(privateKey);
        keyAgreement.doPhase(publicKey, true);
        return keyAgreement.generateSecret();
    }

    // HKDF-SHA256
    public byte[] hkdf(byte[] inputKeyingMaterial, byte[] salt, byte[] info, int length) throws Exception {
        String algorithm = "HmacSHA256";
        int hashLen = 32; // SHA256 length

        // 1. Extract
        if (salt == null || salt.length == 0) {
            salt = new byte[hashLen]; // Default salt
        }
        Mac mac = Mac.getInstance(algorithm);
        mac.init(new SecretKeySpec(salt, algorithm));
        byte[] pseudoRandomKey = mac.doFinal(inputKeyingMaterial);

        // 2. Expand
        mac.init(new SecretKeySpec(pseudoRandomKey, algorithm));
        byte[] result = new byte[length];
        byte[] t = new byte[0];
        byte[] infoBytes = info != null ? info : new byte[0];
        int n = (int) Math.ceil((double) length / hashLen);

        int bytesGenerated = 0;
        for (int i = 1; i <= n; i++) {
            mac.update(t);
            mac.update(infoBytes);
            mac.update((byte) i);
            t = mac.doFinal();

            int copyLen = Math.min(hashLen, length - bytesGenerated);
            System.arraycopy(t, 0, result, bytesGenerated, copyLen);
            bytesGenerated += copyLen;
        }
        return result;
    }

    // Wrap key using AES-ECB (NoPadding as key is 32 bytes)
    public byte[] wrapKey(byte[] keyToWrap, byte[] wrappingKey) throws Exception {
        SecretKeySpec keySpec = new SecretKeySpec(wrappingKey, "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, keySpec);
        return cipher.doFinal(keyToWrap);
    }

    // Unwrap key using AES-ECB
    public byte[] unwrapKey(byte[] wrappedKey, byte[] wrappingKey) throws Exception {
        SecretKeySpec keySpec = new SecretKeySpec(wrappingKey, "AES");
        Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, keySpec);
        return cipher.doFinal(wrappedKey);
    }

    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static class EncryptionResult {
        public byte[] encryptedData;
        public String hash;
        public byte[] key;

        public EncryptionResult(byte[] encryptedData, String hash, byte[] key) {
            this.encryptedData = encryptedData;
            this.hash = hash;
            this.key = key;
        }
    }
}
