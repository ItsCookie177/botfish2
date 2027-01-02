package com.fishbot.adb

import android.content.Context
import android.sun.security.x509.AlgorithmId
import android.sun.security.x509.CertificateAlgorithmId
import android.sun.security.x509.CertificateExtensions
import android.sun.security.x509.CertificateIssuerName
import android.sun.security.x509.CertificateSerialNumber
import android.sun.security.x509.CertificateSubjectName
import android.sun.security.x509.CertificateValidity
import android.sun.security.x509.CertificateVersion
import android.sun.security.x509.CertificateX509Key
import android.sun.security.x509.KeyIdentifier
import android.sun.security.x509.PrivateKeyUsageExtension
import android.sun.security.x509.SubjectKeyIdentifierExtension
import android.sun.security.x509.X500Name
import android.sun.security.x509.X509CertImpl
import android.sun.security.x509.X509CertInfo
import java.io.File
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date

/**
 * Kunci ADB sekali buat, disimpan di penyimpanan privat aplikasi.
 * Private key tidak pernah keluar dari filesDir (backup aplikasi dimatikan).
 */
class AdbKeyStore(context: Context) {

    data class KeyMaterial(
        val privateKey: PrivateKey,
        val certificate: Certificate,
    )

    private val appContext = context.applicationContext

    @Synchronized
    fun loadOrCreate(): KeyMaterial {
        load()?.let { return it }
        val created = generate()
        save(created)
        return created
    }

    fun exists(): Boolean =
        File(appContext.filesDir, KEY_FILE).exists() &&
            File(appContext.filesDir, CERT_FILE).exists()

    fun loadExisting(): KeyMaterial? = load()

    fun delete() {
        runCatching { File(appContext.filesDir, KEY_FILE).delete() }
        runCatching { File(appContext.filesDir, CERT_FILE).delete() }
    }

    private fun load(): KeyMaterial? = runCatching {
        val keyBytes = File(appContext.filesDir, KEY_FILE).readBytes()
        val certBytes = File(appContext.filesDir, CERT_FILE).readBytes()
        val privateKey = KeyFactory.getInstance("RSA")
            .generatePrivate(PKCS8EncodedKeySpec(keyBytes))
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(certBytes.inputStream())
        KeyMaterial(privateKey, certificate)
    }.getOrNull()

    private fun save(material: KeyMaterial) {
        val filesDir = appContext.filesDir
        filesDir.mkdirs()
        val keyFile = File(filesDir, KEY_FILE)
        val certFile = File(filesDir, CERT_FILE)
        appContext.openFileOutput(KEY_FILE, Context.MODE_PRIVATE).use { out ->
            out.write(material.privateKey.encoded)
        }
        appContext.openFileOutput(CERT_FILE, Context.MODE_PRIVATE).use { out ->
            out.write(material.certificate.encoded)
        }
        runCatching {
            keyFile.setReadable(false, false)
            keyFile.setWritable(false, false)
            keyFile.setExecutable(false, false)
            keyFile.setReadable(true, true)
            keyFile.setWritable(true, true)
            certFile.setReadable(false, false)
            certFile.setReadable(true, true)
            certFile.setWritable(false, false)
        }
    }

    private fun generate(): KeyMaterial {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048, SecureRandom())
        val keyPair = generator.generateKeyPair()
        val privateKey = keyPair.private
        val publicKey = keyPair.public

        val subject = "CN=FishBot"
        val algorithm = "SHA256withRSA"
        val notBefore = Date(System.currentTimeMillis() - 24L * 60L * 60L * 1000L)
        val notAfter = Date(System.currentTimeMillis() + 10L * 365L * 24L * 60L * 60L * 1000L)

        val extensions = CertificateExtensions()
        extensions.set(
            "SubjectKeyIdentifier",
            SubjectKeyIdentifierExtension(KeyIdentifier(publicKey).identifier),
        )
        extensions.set(
            "PrivateKeyUsage",
            PrivateKeyUsageExtension(notBefore, notAfter),
        )
        val x500Name = X500Name(subject)
        val info = X509CertInfo()
        info.set("version", CertificateVersion(2))
        info.set(
            "serialNumber",
            CertificateSerialNumber((SecureRandom().nextInt() and Int.MAX_VALUE).coerceAtLeast(1)),
        )
        info.set(
            "algorithmID",
            CertificateAlgorithmId(AlgorithmId.get(algorithm)),
        )
        info.set("subject", CertificateSubjectName(x500Name))
        info.set("key", CertificateX509Key(publicKey))
        info.set("validity", CertificateValidity(notBefore, notAfter))
        info.set("issuer", CertificateIssuerName(x500Name))
        info.set("extensions", extensions)
        val certificate = X509CertImpl(info)
        certificate.sign(privateKey, algorithm)
        return KeyMaterial(privateKey, certificate)
    }

    private companion object {
        const val KEY_FILE = "adb_key.pk8"
        const val CERT_FILE = "adb_cert.der"
    }
}
