/*
 * Heidrun, an accessible IRC client for Android, based on HexDroid
 * Copyright (C) 2026 boxlabs
 * Copyright (C) 2026 Heidrun contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package fail.terrible.dev.heidrun.data

import android.content.Context
import android.net.Uri
import android.util.Base64
import fail.terrible.dev.heidrun.ClientCertDraft
import fail.terrible.dev.heidrun.ClientCertFormat
import fail.terrible.dev.heidrun.TlsClientCert
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.InvalidKeyException
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.EncryptedPrivateKeyInfo
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.GCMParameterSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.KeyPermanentlyInvalidatedException

/**
 * Stores SASL passwords, TLS client certificate password and encrypted PKCS#12 blob
 * outside of SettingsRepository's JSON so they are not persisted in plaintext.
 *
 * This implementation uses an AES-GCM key stored in Android Keystore.
 */
class SecretStore(private val ctx: Context) {

    private val prefs = ctx.getSharedPreferences("heidrun_secrets", Context.MODE_PRIVATE)
    private val rng = SecureRandom()

    private val keyAlias = "heidrun_secrets_aesgcm_v1"

    /** A saved password that [onLost] is told of. */
    enum class Password { SERVER, PROXY, NICKSERV }

    /**
     * Told when a network's saved password can never be read again and has been removed, as its
     * Keystore key is gone, so that it's said: connecting goes on without it. A SASL password is
     * said by its own [SecretResult.KeystoreInvalidated].
     */
    @Volatile var onLost: (networkId: String, which: Password) -> Unit = { _, _ -> }

    private fun deleteKey() {
        runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (ks.containsAlias(keyAlias)) ks.deleteEntry(keyAlias)
        }
    }

    private fun createKey(): SecretKey {
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        kg.init(spec)
        return kg.generateKey()
    }

    private fun isKeyPermanentlyInvalidated(t: Throwable): Boolean {
        var e: Throwable? = t
        while (e != null) {
            if (e is KeyPermanentlyInvalidatedException) return true
            e = e.cause
        }
        return false
    }

    /** One at a time, so two first secrets can't each make a key, the second over the first. */
    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        // Made only when there's none. A key that's there but can't be had this time, as a busy
        // Keystore can fail, would otherwise be replaced for good, and every secret with it.
        if (!ks.containsAlias(keyAlias)) return createKey()
        return ks.getKey(keyAlias, null) as? SecretKey
            ?: throw java.security.KeyStoreException("The key for secrets couldn't be read")
    }

    private fun encryptToB64(plain: ByteArray): String {
        repeat(2) { attempt ->
            val key = getOrCreateKey()
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val ct = cipher.doFinal(plain)
                val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
                return "$ivB64:$ctB64"
            } catch (t: Throwable) {
                // Keystore keys can be invalidated (e.g., lock screen changes). If that happens,
                // regenerate the key and let callers re-enter secrets.
                if (attempt == 0 && (t is InvalidKeyException || isKeyPermanentlyInvalidated(t))) {
                    deleteKey()
                    return@repeat
                }
                throw t
            }
        }
        // Should be unreachable; the loop either returns or throws.
        throw IllegalStateException("Unable to encrypt secret")
    }

    /** What reading a secret gave: its bytes, nothing ever again, or nothing this time. */
    private sealed class Read {
        class Ok(val bytes: ByteArray) : Read()
        /** Its key is gone, or it's damaged: it can never be read. */
        data object Lost : Read()
        /** The Keystore failed this time, and may not next time. */
        data object Failed : Read()
    }

    private fun read(enc: String): Read {
        val parts = enc.split(":", limit = 2)
        if (parts.size != 2) return Read.Lost
        val iv = runCatching { Base64.decode(parts[0], Base64.NO_WRAP) }.getOrNull() ?: return Read.Lost
        val ct = runCatching { Base64.decode(parts[1], Base64.NO_WRAP) }.getOrNull() ?: return Read.Lost

        return try {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, key, spec)
            Read.Ok(cipher.doFinal(ct))
        } catch (t: Throwable) {
            when {
                // If the key was invalidated, drop it so subsequent stores regenerate cleanly.
                t is InvalidKeyException || isKeyPermanentlyInvalidated(t) -> {
                    deleteKey()
                    Read.Lost
                }
                // Encrypted with a key that has since been replaced, or damaged.
                t is javax.crypto.AEADBadTagException -> Read.Lost
                else -> Read.Failed
            }
        }
    }

    private fun decryptFromB64(enc: String): ByteArray? = (read(enc) as? Read.Ok)?.bytes

    /**
     * The secret [enc], or null: with [drop] called when it can never be read, as ciphertext
     * without a usable key (restores / invalidation) would otherwise fail forever. One the Keystore
     * failed to read this time is kept, to be read next time.
     */
    private inline fun readOrDrop(enc: String, drop: () -> Unit): ByteArray? = when (val r = read(enc)) {
        is Read.Ok -> r.bytes
        Read.Lost -> {
            drop()
            null
        }
        Read.Failed -> null
    }

    /**
     * Result of a secret lookup — distinguishes "never set", "decrypted OK", and
     * "Keystore key invalidated" so callers can show the right message to the user.
     */
    sealed class SecretResult {
        data object NotSet : SecretResult()
        data class Value(val secret: String) : SecretResult()
        /**
         * The Keystore key was invalidated (biometric change, Keystore reset). The stored
         * ciphertext has been cleared; the caller should ask the user to re-enter the credential in
         * Network Settings.
         */
        data object KeystoreInvalidated : SecretResult()
        /** It's saved, but the Keystore couldn't be used just now. Kept, to be tried again. */
        data object Unavailable : SecretResult()
    }

    fun getSaslPasswordResult(networkId: String): SecretResult {
        val enc = prefs.getString("sasl:$networkId", null) ?: return SecretResult.NotSet
        return when (val r = read(enc)) {
            is Read.Ok -> SecretResult.Value(r.bytes.toString(Charsets.UTF_8))
            Read.Lost -> {
                clearSaslPassword(networkId)
                SecretResult.KeystoreInvalidated
            }
            Read.Failed -> SecretResult.Unavailable
        }
    }

    fun getSaslPassword(networkId: String): String? {
        val enc = prefs.getString("sasl:$networkId", null) ?: return null
        val bytes = readOrDrop(enc) { clearSaslPassword(networkId) } ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun setSaslPassword(networkId: String, password: String) {
        prefs.edit().putString("sasl:$networkId", encryptToB64(password.toByteArray(Charsets.UTF_8))).apply()
    }

    fun clearSaslPassword(networkId: String) {
        prefs.edit().remove("sasl:$networkId").apply()
    }

    fun getServerPassword(networkId: String): String? {
        val enc = prefs.getString("pass:$networkId", null) ?: return null
        val bytes = readOrDrop(enc) {
            clearServerPassword(networkId)
            onLost(networkId, Password.SERVER)
        } ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun setServerPassword(networkId: String, password: String) {
        prefs.edit().putString("pass:$networkId", encryptToB64(password.toByteArray(Charsets.UTF_8))).apply()
    }

    fun clearServerPassword(networkId: String) {
        prefs.edit().remove("pass:$networkId").apply()
    }

    /**
     * SOCKS proxy password (RFC 1929 user/pass auth), stored encrypted exactly like the
     * server and SASL passwords so it never lands in the networks JSON or a backup export.
     */
    fun getProxyPassword(networkId: String): String? {
        val enc = prefs.getString("proxypass:$networkId", null) ?: return null
        val bytes = readOrDrop(enc) {
            clearProxyPassword(networkId)
            onLost(networkId, Password.PROXY)
        } ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun setProxyPassword(networkId: String, password: String) {
        prefs.edit().putString("proxypass:$networkId", encryptToB64(password.toByteArray(Charsets.UTF_8))).apply()
    }

    fun clearProxyPassword(networkId: String) {
        prefs.edit().remove("proxypass:$networkId").apply()
    }

    /** The NickServ password, sent as IDENTIFY on connecting; stored encrypted like the others. */
    fun getNickServPassword(networkId: String): String? {
        val enc = prefs.getString("nickservpass:$networkId", null) ?: return null
        val bytes = readOrDrop(enc) {
            clearNickServPassword(networkId)
            onLost(networkId, Password.NICKSERV)
        } ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    fun setNickServPassword(networkId: String, password: String) {
        prefs.edit().putString("nickservpass:$networkId", encryptToB64(password.toByteArray(Charsets.UTF_8))).apply()
    }

    fun clearNickServPassword(networkId: String) {
        prefs.edit().remove("nickservpass:$networkId").apply()
    }


    /**
     * Import a client certificate/key selection from the Network Edit screen.
     *
     * Internally this stores an encrypted PKCS#12 blob plus (optionally) a password.
     */
    fun importClientCert(networkId: String, draft: ClientCertDraft): StoredClientCert {
        val label = draft.displayName?.takeIf { it.isNotBlank() }

        val (pkcs12Bytes, storePassword, effectiveLabel) = when (draft.format) {
            ClientCertFormat.PKCS12 -> {
                val bytes = readBytesFromUri(draft.uri)
                Triple(bytes, draft.password, label)
            }
            ClientCertFormat.PEM_BUNDLE -> {
                val pem = readBytesFromUri(draft.uri)
                val pkcs12 = buildPkcs12FromPem(
                    certBytes = pem,
                    keyBytes = pem,
                    keyPassword = draft.password
                )
                // We always store our generated PKCS#12 with an empty password for compatibility.
                Triple(pkcs12, "", label ?: "Client certificate")
            }
            ClientCertFormat.CERT_AND_KEY -> {
                val cert = readBytesFromUri(draft.uri)
                val keyUri = draft.keyUri ?: throw IllegalArgumentException("Please select both a certificate and a key")
                val key = readBytesFromUri(keyUri)
                val pkcs12 = buildPkcs12FromPem(
                    certBytes = cert,
                    keyBytes = key,
                    keyPassword = draft.password
                )
                Triple(pkcs12, "", label ?: "Client certificate")
            }
        }

        val certId = "p12_" + java.util.UUID.randomUUID().toString()
        val dir = File(ctx.filesDir, "client_certs").apply { mkdirs() }
        val outFile = File(dir, "$certId.bin")
        outFile.writeBytes(encryptToB64(pkcs12Bytes).toByteArray(StandardCharsets.UTF_8))

        // If the PKCS#12 we imported/created requires a password, store it. For our generated
        // PKCS#12 (from PEM), we intentionally store an empty password so later loads use a
        // non-null char[] (some providers treat null differently).
        if (storePassword != null) {
            prefs.edit().putString(
                "p12pwd:$networkId:$certId",
                encryptToB64(storePassword.toByteArray(StandardCharsets.UTF_8))
            ).apply()
        } else {
            prefs.edit().remove("p12pwd:$networkId:$certId").apply()
        }

        return StoredClientCert(certId = certId, label = effectiveLabel)
    }

    /** Back-compat helper for older call sites. */
    fun importClientCert(networkId: String, uri: Uri, displayLabel: String?, password: String?): StoredClientCert {
        return importClientCert(
            networkId,
            ClientCertDraft(
                format = ClientCertFormat.PKCS12,
                uri = uri,
                password = password,
                displayName = displayLabel
            )
        )
    }

    fun removeClientCert(networkId: String, certId: String?) {
        if (certId.isNullOrBlank()) return
        val dir = File(ctx.filesDir, "client_certs")
        File(dir, "$certId.bin").delete()
        prefs.edit().remove("p12pwd:$networkId:$certId").apply()
    }

    fun loadTlsClientCert(networkId: String, certId: String?): TlsClientCert? {
        if (certId.isNullOrBlank()) return null
        val dir = File(ctx.filesDir, "client_certs")
        val f = File(dir, "$certId.bin")
        if (!f.exists()) return null
        val enc = f.readText()
        val pkcs12 = try { decryptFromB64(enc) } catch (_: Throwable) { null } ?: return null

        val pwdEnc = prefs.getString("p12pwd:$networkId:$certId", null)
        val pwd = if (pwdEnc != null) {
            try { decryptFromB64(pwdEnc)?.toString(Charsets.UTF_8) } catch (_: Throwable) { null }
        } else null

        return TlsClientCert(pkcs12 = pkcs12, password = pwd)
    }

    /** Read up to [limit] bytes (InputStream.readNBytes needs API 33). */
    private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buf, 0, minOf(buf.size, limit - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun readBytesFromUri(uri: Uri): ByteArray {
        val maxBytes = 2 * 1024 * 1024 // 2 MB — no real certificate is larger than this
        val stream = ctx.contentResolver.openInputStream(uri)
            ?: throw IllegalArgumentException("Unable to open file")
        return stream.use { input ->
            // Read at most one byte past the cap, so a huge file can't exhaust memory.
            val bytes = input.readNBytesCompat(maxBytes + 1)
            if (bytes.size > maxBytes)
                throw IllegalArgumentException("File is too large (max 2 MB for a client certificate)")
            bytes
        }
    }

    private data class PemBlock(val type: String, val der: ByteArray)

    private fun parsePemBlocks(bytes: ByteArray): List<PemBlock> {
        val text = try {
            bytes.toString(Charsets.UTF_8)
        } catch (_: Throwable) {
            return emptyList()
        }
        val rx = Regex("-----BEGIN ([^-]+)-----([\\s\\S]*?)-----END \\1-----")
        return rx.findAll(text).mapNotNull { m ->
            val type = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val b64 = m.groupValues.getOrNull(2)?.replace(Regex("\\s"), "") ?: return@mapNotNull null
            val der = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return@mapNotNull null
            PemBlock(type = type, der = der)
        }.toList()
    }

    private fun parseCertificates(certBytes: ByteArray): List<X509Certificate> {
        val blocks = parsePemBlocks(certBytes)
        val cf = CertificateFactory.getInstance("X.509")
        if (blocks.isNotEmpty()) {
            val certs = blocks.filter { it.type.equals("CERTIFICATE", ignoreCase = true) }
                .mapNotNull { b ->
                    runCatching {
                        cf.generateCertificate(ByteArrayInputStream(b.der)) as X509Certificate
                    }.getOrNull()
                }
            if (certs.isNotEmpty()) return certs
        }

        // DER fallback
        return listOf(
            cf.generateCertificate(ByteArrayInputStream(certBytes)) as X509Certificate
        )
    }

    private fun parsePrivateKey(keyBytes: ByteArray, password: String?): PrivateKey {
        val blocks = parsePemBlocks(keyBytes)
        if (blocks.isNotEmpty()) {
            // Prefer an unencrypted PKCS#8 key if present.
            blocks.firstOrNull { it.type.equals("PRIVATE KEY", ignoreCase = true) }?.let { b ->
                return decodePkcs8PrivateKey(b.der)
            }

            // PKCS#8 encrypted key.
            blocks.firstOrNull { it.type.equals("ENCRYPTED PRIVATE KEY", ignoreCase = true) }?.let { b ->
                val pwd = password ?: throw IllegalArgumentException("This private key is encrypted; please enter the key password")
                val epi = EncryptedPrivateKeyInfo(b.der)
                val skf = SecretKeyFactory.getInstance(epi.algName)
                val pbeKey = skf.generateSecret(PBEKeySpec(pwd.toCharArray()))
                val cipher = Cipher.getInstance(epi.algName)
                val params = epi.algParameters
                if (params != null) cipher.init(Cipher.DECRYPT_MODE, pbeKey, params) else cipher.init(Cipher.DECRYPT_MODE, pbeKey)
                val ks = epi.getKeySpec(cipher)
                return decodePkcs8PrivateKey(ks.encoded)
            }

            // RSA PKCS#1 key (common in client.key PEMs).
            blocks.firstOrNull { it.type.equals("RSA PRIVATE KEY", ignoreCase = true) }?.let { b ->
                val pkcs8 = wrapRsaPkcs1ToPkcs8(b.der)
                val kf = KeyFactory.getInstance("RSA")
                return kf.generatePrivate(PKCS8EncodedKeySpec(pkcs8))
            }

            // EC key in SEC1 form, as `openssl ec` and `openssl ecparam -genkey` write it.
            blocks.firstOrNull { it.type.equals("EC PRIVATE KEY", ignoreCase = true) }?.let { b ->
                return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(wrapEcSec1ToPkcs8(b.der)))
            }

            // If we got here, it's a PEM we don't support yet.
            val t = blocks.first().type
            throw IllegalArgumentException("Unsupported PEM key type: $t. Please use a PKCS#8 PRIVATE KEY.")
        }

        // DER fallback: treat as PKCS#8
        return decodePkcs8PrivateKey(keyBytes)
    }

    private fun decodePkcs8PrivateKey(pkcs8: ByteArray): PrivateKey {
        val spec = PKCS8EncodedKeySpec(pkcs8)
        val algs = listOf("RSA", "EC", "DSA", "Ed25519")
        var last: Throwable? = null
        for (a in algs) {
            try {
                return KeyFactory.getInstance(a).generatePrivate(spec)
            } catch (t: Throwable) {
                last = t
            }
        }
        // Ed25519, as Libera's guide makes, needs Android's crypto from 2025 or later.
        if (isEd25519(pkcs8)) throw IllegalArgumentException(
            "This phone can't use an Ed25519 key yet. Use Certificate for this network instead, or make the key with -newkey ec or -newkey rsa", last)
        throw IllegalArgumentException("Unable to parse private key", last)
    }

    private fun buildPkcs12FromPem(certBytes: ByteArray, keyBytes: ByteArray, keyPassword: String?): ByteArray {
        val certs = parseCertificates(certBytes)
        val key = parsePrivateKey(keyBytes, keyPassword)
        // The key's own certificate first, then the rest of the chain. A key that signs for
        // none of them would only fail later, at the server, without saying why.
        val leaf = certs.firstOrNull { signsFor(key, it) }
            ?: throw IllegalArgumentException("The private key doesn't match the certificate; please choose the key made with it")
        val chain = listOf(leaf) + (certs - leaf)

        val pwdChars = charArrayOf() // empty
        val ks = KeyStore.getInstance("PKCS12")
        ks.load(null, pwdChars)
        ks.setKeyEntry("client", key, pwdChars, chain.toTypedArray())

        val out = ByteArrayOutputStream()
        ks.store(out, pwdChars)
        return out.toByteArray()
    }

    /** Whether a PKCS#8 key is Ed25519: its algorithm is OID 1.3.101.112. */
    private fun isEd25519(pkcs8: ByteArray): Boolean = runCatching {
        org.bouncycastle.asn1.pkcs.PrivateKeyInfo.getInstance(pkcs8).privateKeyAlgorithm.algorithm.id == "1.3.101.112"
    }.getOrDefault(false)

    /** Whether [key] signs what [cert]'s public key verifies: they're a pair. */
    private fun signsFor(key: PrivateKey, cert: X509Certificate): Boolean = runCatching {
        val alg = when (key.algorithm) {
            // Android names it by its OID.
            "Ed25519", "EdDSA", "1.3.101.112" -> "Ed25519"
            "EC" -> "SHA256withECDSA"
            "DSA" -> "SHA256withDSA"
            else -> "SHA256with" + key.algorithm
        }
        val data = "heidrun".toByteArray()
        val sig = Signature.getInstance(alg).apply { initSign(key); update(data) }.sign()
        Signature.getInstance(alg).apply { initVerify(cert.publicKey); update(data) }.verify(sig)
    }.getOrDefault(false)

    // Minimal DER encoder utilities (for wrapping RSA PKCS#1 into PKCS#8).
    private fun derLen(len: Int): ByteArray {
        if (len < 128) return byteArrayOf(len.toByte())
        var v = len
        val tmp = ArrayList<Byte>()
        while (v > 0) {
            tmp.add(0, (v and 0xFF).toByte())
            v = v ushr 8
        }
        val out = ByteArray(1 + tmp.size)
        out[0] = (0x80 or tmp.size).toByte()
        for (i in tmp.indices) out[i + 1] = tmp[i]
        return out
    }

    private fun derTlv(tag: Int, value: ByteArray): ByteArray {
        val len = derLen(value.size)
        val out = ByteArray(1 + len.size + value.size)
        out[0] = tag.toByte()
        System.arraycopy(len, 0, out, 1, len.size)
        System.arraycopy(value, 0, out, 1 + len.size, value.size)
        return out
    }

    private fun derSeq(vararg parts: ByteArray): ByteArray {
        val total = parts.sumOf { it.size }
        val buf = ByteArray(total)
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, buf, pos, p.size)
            pos += p.size
        }
        return derTlv(0x30, buf)
    }

    private fun derIntZero(): ByteArray = derTlv(0x02, byteArrayOf(0x00))

    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)

    private fun derOidRsaEncryption(): ByteArray = byteArrayOf(
        0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x01
    )

    private fun derOctetString(bytes: ByteArray): ByteArray = derTlv(0x04, bytes)

    private fun wrapRsaPkcs1ToPkcs8(pkcs1: ByteArray): ByteArray {
        val algId = derSeq(derOidRsaEncryption(), derNull())
        return derSeq(derIntZero(), algId, derOctetString(pkcs1))
    }

    /** A SEC1 EC key in PKCS#8, naming the curve the key names. */
    private fun wrapEcSec1ToPkcs8(sec1: ByteArray): ByteArray {
        val curve = org.bouncycastle.asn1.sec.ECPrivateKey.getInstance(sec1).parametersObject
            ?: throw IllegalArgumentException("This EC private key doesn't name its curve; please use a PKCS#8 PRIVATE KEY")
        val algId = org.bouncycastle.asn1.x509.AlgorithmIdentifier(
            org.bouncycastle.asn1.x9.X9ObjectIdentifiers.id_ecPublicKey, curve)
        return org.bouncycastle.asn1.pkcs.PrivateKeyInfo(algId, org.bouncycastle.asn1.sec.ECPrivateKey.getInstance(sec1)).encoded
    }

    data class StoredClientCert(val certId: String, val label: String?)

    // ── End-to-end encryption keys ──
    // Per-(networkId, target) FiSH (+OK) keys, in the same Keystore-wrapped envelope as
    // passwords, under an "e2e:" prefix: e2e:<netId>:<target>:scheme and e2e:<netId>:<target>:key.
    // Targets are lowercased by the caller. Invalidated keys read as "no key". Not included in
    // backups.

    /**
     * Lightweight tuple returned by [listE2eKeys] for hydrating the in-memory
     * keystore cache at first-touch.
     */
    data class StoredE2eKey(val target: String, val schemeName: String, val keyBytes: ByteArray)

    private fun e2eKeyName(networkId: String, target: String) = "e2e:$networkId:$target:key"
    private fun e2eSchemeName(networkId: String, target: String) = "e2e:$networkId:$target:scheme"

    /**
     * Store [keyBytes] for ([networkId], [target]) under [schemeName], replacing any entry. Throws
     * like [setSaslPassword] when encryption fails.
     */
    fun setE2eKey(networkId: String, target: String, schemeName: String, keyBytes: ByteArray) {
        val enc = encryptToB64(keyBytes)
        prefs.edit()
            .putString(e2eKeyName(networkId, target), enc)
            .putString(e2eSchemeName(networkId, target), schemeName)
            .apply()
    }

    fun clearE2eKey(networkId: String, target: String) {
        prefs.edit()
            .remove(e2eKeyName(networkId, target))
            .remove(e2eSchemeName(networkId, target))
            .apply()
    }

    /**
     * Returns every stored E2E key for [networkId]. Called once per network at
     * first touch by [E2eKeyStore] to populate its in-memory cache; subsequent
     * gets are pure memory. A single full scan is cheaper than per-key prefs
     * lookups for the realistic case where a user has at most a few dozen
     * encrypted targets.
     */
    fun listE2eKeys(networkId: String): List<StoredE2eKey> {
        val keyPrefix = "e2e:$networkId:"
        val keySuffix = ":key"
        val out = mutableListOf<StoredE2eKey>()
        for ((prefKey, _) in prefs.all) {
            if (!prefKey.startsWith(keyPrefix) || !prefKey.endsWith(keySuffix)) continue
            val target = prefKey.substring(keyPrefix.length, prefKey.length - keySuffix.length)
            val schemeName = prefs.getString(e2eSchemeName(networkId, target), null) ?: continue
            val encB64 = prefs.getString(prefKey, null) ?: continue
            val keyBytes = decryptFromB64(encB64) ?: continue
            out += StoredE2eKey(target, schemeName, keyBytes)
        }
        return out
    }

    /** Removes every E2E key for [networkId]; called when a network profile is deleted. */
    fun clearAllE2eKeysForNetwork(networkId: String) {
        val prefix = "e2e:$networkId:"
        val toRemove = prefs.all.keys.filter { it.startsWith(prefix) }
        if (toRemove.isEmpty()) return
        val ed = prefs.edit()
        for (k in toRemove) ed.remove(k)
        ed.apply()
    }

    /** The (network, target) of each +AGM key stored, from before +AGM was removed. */
    fun agmKeyTargets(): List<Pair<String, String>> =
        agmSchemeNames(prefs.all).mapNotNull { k ->
            // e2e:<netId>:<target>:scheme. A target has no ':' in it, so it's after the last.
            val mid = k.removePrefix("e2e:").removeSuffix(":scheme")
            val net = mid.substringBeforeLast(':', "")
            val target = mid.substringAfterLast(':')
            if (net.isEmpty() || target.isEmpty()) null else net to target
        }

    /**
     * Deletes what +AGE and +AGM kept here, as both were removed: +AGE's identity, pinned keys
     * and held messages, and every +AGM key. False when it couldn't be written, to be tried again.
     */
    fun removeAgeAndAgm(): Boolean {
        val all = prefs.all
        val ed = prefs.edit()
        for (k in all.keys) if (k.startsWith("age:")) ed.remove(k)
        for (k in agmSchemeNames(all)) ed.remove(k).remove(k.removeSuffix(":scheme") + ":key")
        return ed.commit()
    }

    private fun agmSchemeNames(all: Map<String, *>): List<String> =
        all.filter { (k, v) -> k.startsWith("e2e:") && k.endsWith(":scheme") && v == "AGM" }.keys.toList()

    // ── Off-the-Record: the DSA key and trusted fingerprints, as opaque blobs ──

    fun getOtrBlob(name: String): ByteArray? {
        val enc = prefs.getString("otr:$name", null) ?: return null
        return decryptFromB64(enc)
    }

    fun setOtrBlob(name: String, blob: ByteArray) {
        prefs.edit().putString("otr:$name", encryptToB64(blob)).apply()
    }

    /** Whether a blob is stored under [name], whether or not it can still be read. */
    fun hasOtrBlob(name: String): Boolean = prefs.contains("otr:$name")

    fun removeOtrBlob(name: String) {
        prefs.edit().remove("otr:$name").apply()
    }
}