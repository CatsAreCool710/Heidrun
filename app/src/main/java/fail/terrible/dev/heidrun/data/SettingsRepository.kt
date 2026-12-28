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
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import fail.terrible.dev.heidrun.CapPrefs
import fail.terrible.dev.heidrun.ChatFontStyle
import fail.terrible.dev.heidrun.SaslConfig
import fail.terrible.dev.heidrun.SaslMechanism
import fail.terrible.dev.heidrun.UiSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant



private const val STORE_NAME = "heidrun_prefs"

@Volatile private var appStore: DataStore<Preferences>? = null
private val appStoreLock = Any()

/** The app's own store, one for the process, as preferencesDataStore keeps it, in the same file. */
private val Context.dataStore: DataStore<Preferences>
    get() = appStore ?: synchronized(appStoreLock) {
        appStore ?: applicationContext.let { app ->
            PreferenceDataStoreFactory.create(
                corruptionHandler = settingsFileDamaged { app.preferencesDataStoreFile(STORE_NAME) },
            ) { app.preferencesDataStoreFile(STORE_NAME) }.also { appStore = it }
        }
    }

/**
 * What a settings file that can't be parsed is replaced with: nothing, so Heidrun starts as
 * new rather than failing at every start. The damaged [file] is kept beside it, as
 * "...damaged", in case something can be got back from it.
 */
internal fun settingsFileDamaged(file: () -> File): ReplaceFileCorruptionHandler<Preferences> =
    ReplaceFileCorruptionHandler {
        runCatching { file().let { f -> f.copyTo(File(f.path + ".damaged"), overwrite = true) } }
        emptyPreferences()
    }

/**
 * Writes to the store from a background thread, whoever asks. DataStore applies a change on the
 * caller's own dispatcher, so a write asked for on the main thread made its writer wait for the
 * main thread while holding the store: work there for nothing in the app, and in tests, where the
 * main thread is stopped when one ends, a write left mid-way held every later write up for good.
 *
 * One lane, not the whole IO pool: writes reach the store in the order they were asked for, as
 * they did from the main thread. Many write a whole snapshot, such as a network saved twice in a
 * row, so one overtaking another would put the older back.
 */
private val storeLane = Dispatchers.IO.limitedParallelism(1)


/**
 * The backup format this build writes and the newest it reads: bumped when the schema gains fields
 * whose absence in a round-trip through an older build would silently change behaviour.
 */
private const val BACKUP_VERSION = 7

/**
 * The app's settings, networks and per-conversation settings, kept in [store]: the app's own,
 * or in a test, one of the test's, so what one test saves never reaches the next.
 */
class SettingsRepository(
    private val ctx: Context,
    private val store: DataStore<Preferences> = ctx.dataStore,
) {

    val secretStore: SecretStore = SecretStore(ctx.applicationContext)

    /** How many of the store's readers are between a read that failed and the next that works. */
    private val failingReads = java.util.concurrent.atomic.AtomicInteger()

    /**
     * The store's contents. When the file can't be read just now: none, rather than a crash, and
     * read again, soon and then less often, until it can be, when what's saved comes through.
     */
    private fun readable(): Flow<Preferences> = flow {
        var failing = false
        var given = false
        try {
            emitAll(store.data
                .onEach {
                    given = true
                    if (failing) { failing = false; failingReads.decrementAndGet() }
                }
                .retryWhen { e, attempt ->
                    if (e !is IOException) return@retryWhen false
                    if (!failing) { failing = true; failingReads.incrementAndGet() }
                    // None only when nothing was read yet; after, what was read stays.
                    if (!given) { given = true; emit(emptyPreferences()) }
                    delay(minOf(30_000L, 1_000L shl attempt.coerceAtMost(5L).toInt()))
                    true
                })
        } finally {
            if (failing) failingReads.decrementAndGet()
        }
    }

    /**
     * Writes to the store, unless a read of it is failing: what's shown meanwhile is the defaults,
     * and a change made from them, as `/set` or reordering networks makes, would replace what's
     * saved. Refused as the write would be if the file still couldn't be read.
     */
    private suspend fun editStore(transform: suspend (MutablePreferences) -> Unit) {
        if (failingReads.get() > 0) throw IOException("The saved settings couldn't be read")
        withContext(storeLane) { store.edit(transform) }
    }
    private object Keys {
        val SETTINGS_JSON = stringPreferencesKey("settings_json")
        val NETWORKS_JSON = stringPreferencesKey("networks_json")
        val LAST_NETWORK_ID = stringPreferencesKey("last_network_id")
        val DESIRED_NETWORK_IDS_JSON = stringPreferencesKey("desired_network_ids_json")
        val SECRETS_MIGRATED_V1 = booleanPreferencesKey("secrets_migrated_v1")
    
        val SECRETS_MIGRATED_V2 = booleanPreferencesKey("secrets_migrated_v2")
        val LANGUAGE_FOLLOWS_PHONE_V1 = booleanPreferencesKey("language_follows_phone_v1")
        val UNUSABLE_TLS_OFF_V1 = booleanPreferencesKey("unusable_tls_off_v1")
        val CHANNEL_PREFS_JSON = stringPreferencesKey("channel_prefs_json")
    }

    val settingsFlow: Flow<UiSettings> = readable().map { prefs ->
        parseSettings(prefs[Keys.SETTINGS_JSON])
    }

    /**
     * The settings as saved, after every write before this: read in the store's own update,
     * changing nothing, as [settingsFlow] can still give what was there before the last write.
     */
    suspend fun savedSettings(): UiSettings =
        parseSettings(withContext(storeLane) { store.updateData { it } }[Keys.SETTINGS_JSON])

    val networksFlow: Flow<List<NetworkProfile>> = readable().map { prefs ->
        parseNetworks(prefs[Keys.NETWORKS_JSON])
    }

    /** The networks as saved, after every write before this, as [savedSettings] reads the settings. */
    suspend fun savedNetworks(): List<NetworkProfile> =
        parseNetworks(withContext(storeLane) { store.updateData { it } }[Keys.NETWORKS_JSON])

    /** Per-buffer settings, keyed by [ChannelPrefsCodec.keyFor]. */
    val channelPrefsFlow: Flow<Map<String, ChannelPrefs>> = readable()
        .map { prefs -> prefs[Keys.CHANNEL_PREFS_JSON] }
        .distinctUntilChanged()
        .map { ChannelPrefsCodec.decode(it) }

    /** The per-buffer settings as saved, after every write before this, as [savedSettings] reads the settings. */
    suspend fun savedChannelPrefs(): Map<String, ChannelPrefs> =
        ChannelPrefsCodec.decode(withContext(storeLane) { store.updateData { it } }[Keys.CHANNEL_PREFS_JSON])

    /** Sets or, with [value] null or default, clears one buffer's settings. */
    suspend fun setChannelPrefs(bufferKey: String, value: ChannelPrefs?) {
        editStore { prefs ->
            val all = ChannelPrefsCodec.decode(prefs[Keys.CHANNEL_PREFS_JSON]).toMutableMap()
            val key = ChannelPrefsCodec.keyFor(bufferKey)
            if (value == null || value.isDefault) all.remove(key) else all[key] = value
            prefs[Keys.CHANNEL_PREFS_JSON] = ChannelPrefsCodec.encode(all)
        }
    }

    /** Applies [transform] to one buffer's stored settings in a single read and write. */
    suspend fun updateChannelPrefs(bufferKey: String, transform: (ChannelPrefs) -> ChannelPrefs) {
        editStore { prefs ->
            val all = ChannelPrefsCodec.decode(prefs[Keys.CHANNEL_PREFS_JSON]).toMutableMap()
            val key = ChannelPrefsCodec.keyFor(bufferKey)
            val next = transform(all[key] ?: ChannelPrefs())
            if (next.isDefault) all.remove(key) else all[key] = next
            prefs[Keys.CHANNEL_PREFS_JSON] = ChannelPrefsCodec.encode(all)
        }
    }

    /** Clears the settings of every buffer on [networkId]. */
    suspend fun removeChannelPrefsForNetwork(networkId: String) {
        editStore { prefs ->
            val all = ChannelPrefsCodec.decode(prefs[Keys.CHANNEL_PREFS_JSON])
            val prefix = ChannelPrefsCodec.keyFor("$networkId::")
            val kept = all.filterKeys { !it.startsWith(prefix) }
            if (kept.size != all.size) prefs[Keys.CHANNEL_PREFS_JSON] = ChannelPrefsCodec.encode(kept)
        }
    }

    val lastNetworkIdFlow: Flow<String?> = readable().map { prefs ->
        prefs[Keys.LAST_NETWORK_ID]
    }


    /**
     * Networks the user wants to stay connected to ("Always connected").
     *
     * This is deliberately separate from NetworkProfile.autoConnect (startup behavior) so that
     * once a user hits "Connect", we can restore and keep trying across process death / service restarts.
     */
    val desiredNetworkIdsFlow: Flow<Set<String>> = readable().map { prefs ->
        parseDesiredNetworkIds(prefs[Keys.DESIRED_NETWORK_IDS_JSON])
    }

    /**
     * True the first time only, for the one-time move of a language set to the phone's own, as
     * setup used to set it, back to following the phone.
     */
    suspend fun claimLanguageMigration(): Boolean {
        var first = false
        editStore { prefs ->
            if (prefs[Keys.LANGUAGE_FOLLOWS_PHONE_V1] != true) {
                first = true
                prefs[Keys.LANGUAGE_FOLLOWS_PHONE_V1] = true
            }
        }
        return first
    }

    /** Once: the networks Heidrun came with that can't connect over TLS go without, if still as they came. */
    suspend fun turnOffUnusableTlsOnce() {
        editStore { prefs ->
            if (prefs[Keys.UNUSABLE_TLS_OFF_V1] == true) return@editStore
            prefs[Keys.UNUSABLE_TLS_OFF_V1] = true
            // A list never saved is the one Heidrun comes with now.
            val raw = prefs[Keys.NETWORKS_JSON] ?: return@editStore
            val list = parseNetworks(raw)
            val next = list.map(KnownNetworks::withoutUnusableTls)
            if (next != list) prefs[Keys.NETWORKS_JSON] = toNetworksJson(next).toString()
        }
    }

    /**
     * One-time migration:
     * - Move any legacy plaintext SASL passwords from networks_json into [secretStore]
     * - Remove saslPassword from persisted JSON so it is not backed up / copied in cleartext.
     */
    suspend fun migrateLegacySecretsIfNeeded() {
    editStore { prefs ->
        val v1Done = prefs[Keys.SECRETS_MIGRATED_V1] == true
        val v2Done = prefs[Keys.SECRETS_MIGRATED_V2] == true
        if (v1Done && v2Done) return@editStore

        val raw = prefs[Keys.NETWORKS_JSON]
        if (!raw.isNullOrBlank()) {
            // Migration runs inside runCatching, so a failure is logged and the migration flags are
            // still set below.
            runCatching {
                val arr = JSONArray(raw)
                var changed = false
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "")
                    if (id.isBlank()) continue

                    if (!v1Done) {
                        val legacySasl = o.optString("saslPassword", "")
                        if (legacySasl.isNotBlank()) {
                            secretStore.setSaslPassword(id, legacySasl)
                            o.remove("saslPassword")
                            changed = true
                        }
                    }

                    if (!v2Done) {
                        val legacyServerPass = o.optString("serverPassword", "")
                        if (legacyServerPass.isNotBlank()) {
                            secretStore.setServerPassword(id, legacyServerPass)
                            o.remove("serverPassword")
                            changed = true
                        }
                    }
                }

                if (changed) {
                    prefs[Keys.NETWORKS_JSON] = arr.toString()
                }
            }.onFailure { e ->
                android.util.Log.e("SettingsRepo", "Secret migration failed — marking done to prevent infinite retry", e)
                // We intentionally mark migration as done even on failure: corrupt/unreadable data
                // won't be fixed by retrying, and retrying on every launch creates startup lag
                // without benefit. Users who lost passwords can re-enter them manually.
            }
        }

        // Always mark migration flags; the runCatching above ensures we reach this line even
        // if the migration body threw an exception.
        if (!v1Done) prefs[Keys.SECRETS_MIGRATED_V1] = true
        if (!v2Done) prefs[Keys.SECRETS_MIGRATED_V2] = true
    }
}


	suspend fun updateSettings(update: (UiSettings) -> UiSettings) {
        editStore { prefs ->
            val current = parseSettings(prefs[Keys.SETTINGS_JSON])
            val next = update(current)
            prefs[Keys.SETTINGS_JSON] = toSettingsJson(next).toString()
        }
    }

    /**
     * Apply a transformation to the whole network list, as it's stored, in a single DataStore
     * write. Never save a list or profile read earlier instead: it would put back whatever has
     * changed since.
     */
    suspend fun updateNetworks(transform: (List<NetworkProfile>) -> List<NetworkProfile>) {
        editStore { prefs ->
            val list = parseNetworks(prefs[Keys.NETWORKS_JSON])
            val next = transform(list)
            if (next != list) prefs[Keys.NETWORKS_JSON] = toNetworksJson(next).toString()
        }
    }

    suspend fun upsertNetwork(profile: NetworkProfile) {
        editStore { prefs ->
            val list = parseNetworks(prefs[Keys.NETWORKS_JSON]).toMutableList()
            val idx = list.indexOfFirst { it.id == profile.id }
            if (idx >= 0) list[idx] = profile else list.add(profile)
            prefs[Keys.NETWORKS_JSON] = toNetworksJson(list).toString()
        }
    }

    /**
     * Apply a transformation to a single network profile identified by [id].
     * A no-op if the network does not exist. Used by TOFU fingerprint persistence and other
     * targeted single-field updates that don't require a full profile replace.
     */
    suspend fun updateNetworkProfile(id: String, transform: (NetworkProfile) -> NetworkProfile) {
        editStore { prefs ->
            val list = parseNetworks(prefs[Keys.NETWORKS_JSON]).toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx >= 0) {
                list[idx] = transform(list[idx])
                prefs[Keys.NETWORKS_JSON] = toNetworksJson(list).toString()
            }
        }
    }

    suspend fun deleteNetwork(id: String) {
        editStore { prefs ->
            val list = parseNetworks(prefs[Keys.NETWORKS_JSON]).filterNot { it.id == id }
            prefs[Keys.NETWORKS_JSON] = toNetworksJson(list).toString()
            if (prefs[Keys.LAST_NETWORK_ID] == id) prefs.remove(Keys.LAST_NETWORK_ID)
        }
    }

    suspend fun setLastNetworkId(id: String?) {
        editStore { prefs ->
            if (id == null) prefs.remove(Keys.LAST_NETWORK_ID) else prefs[Keys.LAST_NETWORK_ID] = id
        }
    }


    suspend fun setDesiredNetworkIds(ids: Set<String>) {
        editStore { prefs ->
            prefs[Keys.DESIRED_NETWORK_IDS_JSON] = toDesiredNetworkIdsJson(ids).toString()
        }
    }
    private fun parseDesiredNetworkIds(json: String?): Set<String> {
        if (json.isNullOrBlank()) return emptySet()
        return try {
            val arr = JSONArray(json)
            buildSet {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i).takeIf { it.isNotBlank() } ?: continue
                    add(id)
                }
            }
        } catch (_: Throwable) {
            emptySet()
        }
    }

    private fun toDesiredNetworkIdsJson(ids: Set<String>): JSONArray {
        val arr = JSONArray()
        // Keep stable ordering for diffs / easier debugging.
        ids.toList().sorted().forEach { arr.put(it) }
        return arr
    }


    // Settings and networks as JSON (see SettingsJson).
    internal fun parseSettings(json: String?): UiSettings = SettingsJson.parseSettings(json)
    internal fun toSettingsJson(s: UiSettings): JSONObject = SettingsJson.toSettingsJson(s)
    private fun parseNetworks(json: String?): List<NetworkProfile> = SettingsJson.parseNetworks(json)
    private fun toNetworksJson(list: List<NetworkProfile>): JSONArray = SettingsJson.toNetworksJson(list)

    // -----------------------------------------------------------------------------------------
    // Backup / Restore
    // -----------------------------------------------------------------------------------------

    /**
     * What a backup keeps only when encrypted: the passwords, and the services login and
     * on-connect commands, which usually hold one ("/msg NickServ IDENTIFY ...").
     */
    data class BackupSecrets(
        val server: String?,
        val sasl: String?,
        val proxy: String?,
        val serviceAuth: String? = null,
        val autoCommands: String? = null,
        val nickServ: String? = null,
        /** Each auto-join channel's key, by channel name. */
        val channelKeys: Map<String, String>? = null,
    )

    /** What [importBackup] did: profiles it removed, and which restored networks run commands on connect. */
    data class ImportResult(
        val orphanedIds: Set<String>,
        val passwordsRestored: Boolean,
        val runCommands: List<String>,
        /** The imported client certificate of each removed profile that had one, by its id. */
        val orphanedCertIds: Map<String, String> = emptyMap(),
        /** The new names of networks renamed as another in the backup had their name. */
        val renamed: List<String> = emptyList(),
    )

    /** The passwords stored for each of [networks], leaving out networks with none. */
    fun collectSecrets(networks: List<NetworkProfile>): Map<String, BackupSecrets> =
        networks.associate { n ->
            n.id to BackupSecrets(
                server = runCatching { secretStore.getServerPassword(n.id) }.getOrNull()?.takeIf { it.isNotEmpty() },
                sasl = runCatching { secretStore.getSaslPassword(n.id) }.getOrNull()?.takeIf { it.isNotEmpty() },
                proxy = runCatching { secretStore.getProxyPassword(n.id) }.getOrNull()?.takeIf { it.isNotEmpty() },
                serviceAuth = n.serviceAuthCommand?.takeIf { it.isNotBlank() },
                autoCommands = n.autoCommandsText.takeIf { it.isNotBlank() },
                nickServ = runCatching { secretStore.getNickServPassword(n.id) }.getOrNull()?.takeIf { it.isNotEmpty() },
                channelKeys = n.autoJoin.mapNotNull { c -> c.key?.takeIf { it.isNotBlank() }?.let { c.channel to it } }
                    .toMap().takeIf { it.isNotEmpty() },
            )
        }.filterValues { it.server != null || it.sasl != null || it.proxy != null || it.serviceAuth != null || it.autoCommands != null || it.nickServ != null || it.channelKeys != null }

    /**
     * Produce a JSON string representing the current networks, settings and per-buffer settings.
     *
     * TLS client certificates are never included: their keys live in the Android Keystore and
     * cannot leave the device. Passwords are included only with a [passphrase], encrypted with it
     * (see [BackupCrypto]).
     */
    fun exportBackupJson(
        networks: List<NetworkProfile>,
        settings: fail.terrible.dev.heidrun.UiSettings,
        channelPrefs: Map<String, ChannelPrefs> = emptyMap(),
        secrets: Map<String, BackupSecrets> = emptyMap(),
        passphrase: CharArray? = null,
    ): String {
        val root = JSONObject()
        // version: bumped when the schema gains fields whose absence in a round-trip through
        //   an older build would silently change behaviour.
        root.put("version", BACKUP_VERSION)
        root.put("minCompatVersion", 1)
        root.put("app", "Heidrun")
        root.put("exportedAt", java.time.Instant.now().toString())
        root.put(
            "note",
            if (passphrase != null && secrets.isNotEmpty()) "Passwords and channel keys are included, encrypted with a passphrase. TLS certificates are not included. Command aliases are included as written."
            else "Passwords, channel keys and TLS certificates are not included in the backup. Command aliases are included as written."
        )
        root.put("schemaChanges", org.json.JSONArray(listOf(
            "v2: added sortOrder and isFavourite fields on NetworkProfile",
            "v3: added bouncerKind, bouncerClientId, tlsTofuFingerprint on NetworkProfile; " +
                "added rejoinOnKick on UiSettings. bouncerNetworkName pre-v3 profiles are " +
                "migrated to bouncerKind=SOJU on import.",
            "v4: added proxyType, proxyHost, proxyPort, proxyUsername on NetworkProfile (SOCKS/Tor).",
            "v5: updated cap fields",
            "v6: added channelPrefs, ignoreLevels on NetworkProfile, and optional encryptedSecrets " +
                "(Argon2id + AES-256-GCM over the network passwords).",
            "v7: added notifyList on NetworkProfile; themeColor, linkPreviewsEnabled, paste guard, " +
                "notify list, auto-away and bubblesEnabled fields on UiSettings."
        )))
        root.put("settings", toSettingsJson(settings))
        // The services login, on-connect commands and channel keys go only in the encrypted part,
        // below: in the clear they'd hand anyone with the file a NickServ password or a channel.
        root.put("networks", toNetworksJson(networks.map { n ->
            n.copy(autoJoin = n.autoJoin.map { it.copy(key = null) })
        }).also { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.apply {
                remove("serviceAuthCommand")
                remove("autoCommandsText")
            }
        })
        if (channelPrefs.isNotEmpty()) root.put("channelPrefs", JSONObject(ChannelPrefsCodec.encode(channelPrefs)))
        if (passphrase != null && secrets.isNotEmpty()) {
            val plain = JSONObject()
            for ((id, sec) in secrets) {
                plain.put(id, JSONObject().apply {
                    sec.server?.let { put("server", it) }
                    sec.sasl?.let { put("sasl", it) }
                    sec.proxy?.let { put("proxy", it) }
                    sec.serviceAuth?.let { put("serviceAuth", it) }
                    sec.autoCommands?.let { put("autoCommands", it) }
                    sec.nickServ?.let { put("nickServ", it) }
                    sec.channelKeys?.let { put("channelKeys", JSONObject(it)) }
                })
            }
            val bytes = plain.toString().toByteArray(Charsets.UTF_8)
            val sealed = try { BackupCrypto.seal(bytes, passphrase) } finally { bytes.fill(0) }
            root.put("encryptedSecrets", JSONObject().apply {
                put("v", 1)
                put("kdf", "argon2id")
                put("t", sealed.iterations)
                put("m", sealed.memoryKb)
                put("p", sealed.parallelism)
                put("salt", sealed.salt)
                put("iv", sealed.iv)
                put("data", sealed.data)
            })
        }
        return root.toString(2)
    }

    /** True when [json] is a backup carrying encrypted passwords. */
    fun backupHasEncryptedSecrets(json: String): Boolean =
        runCatching { JSONObject(json).optJSONObject("encryptedSecrets") != null }.getOrDefault(false)

    /**
     * The passwords in a backup's encryptedSecrets, keyed by network id.
     *
     * @throws BackupCrypto.WrongPassphrase When [passphrase] doesn't open them.
     */
    private fun openSecrets(o: JSONObject, passphrase: CharArray): Map<String, BackupSecrets> {
        require(o.optString("kdf") == "argon2id") { "Unsupported backup encryption" }
        val sealed = BackupCrypto.Sealed(
            iterations = o.optInt("t"),
            memoryKb = o.optInt("m"),
            parallelism = o.optInt("p"),
            salt = o.optString("salt"),
            iv = o.optString("iv"),
            data = o.optString("data"),
        )
        val bytes = BackupCrypto.open(sealed, passphrase)
        try {
            val plain = JSONObject(String(bytes, Charsets.UTF_8))
            val out = HashMap<String, BackupSecrets>()
            val keys = plain.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val e = plain.optJSONObject(id) ?: continue
                out[id] = BackupSecrets(
                    server = e.optString("server", "").takeIf { it.isNotEmpty() },
                    sasl = e.optString("sasl", "").takeIf { it.isNotEmpty() },
                    proxy = e.optString("proxy", "").takeIf { it.isNotEmpty() },
                    serviceAuth = e.optString("serviceAuth", "").takeIf { it.isNotBlank() },
                    autoCommands = e.optString("autoCommands", "").takeIf { it.isNotBlank() },
                    nickServ = e.optString("nickServ", "").takeIf { it.isNotEmpty() },
                    channelKeys = e.optJSONObject("channelKeys")?.let { o ->
                        buildMap { for (c in o.keys()) o.optString(c, "").takeIf { it.isNotBlank() }?.let { put(c, it) } }
                    }?.takeIf { it.isNotEmpty() },
                )
            }
            return out
        } finally {
            bytes.fill(0)
        }
    }

    /**
     * Import a backup, replacing settings, networks and per-buffer settings with those in [json].
     * With a [passphrase], encrypted passwords in the backup are restored too. Returns the ids of
     * profiles that existed before but aren't in the backup, so the caller can clear their
     * secrets.
     *
     * @throws IllegalArgumentException If the JSON is invalid or its version unsupported.
     * @throws BackupCrypto.WrongPassphrase If [passphrase] doesn't open the passwords.
     */
    /** Where [n] connects: its server, port and TLS, and its proxy, as a password is sent to them. */
    private fun endpoint(n: NetworkProfile) =
        listOf(n.host.trim().lowercase(), n.port, n.useTls, n.proxyType, n.proxyHost.trim().lowercase(), n.proxyPort)

    /**
     * [nameOfItsOwn] gives a restored network a name none of the others before it in the backup
     * has, given its name and theirs.
     */
    suspend fun importBackup(
        json: String,
        passphrase: CharArray? = null,
        nameOfItsOwn: (String, Collection<String>) -> String = { name, _ -> name },
    ): ImportResult {
        // A parse error's message can quote the file, passwords and all, so it isn't passed on.
        val root = try {
            JSONObject(json)
        } catch (e: Throwable) {
            throw org.json.JSONException("Not a valid backup file")
        }
        // Opened before anything is written, so a wrong passphrase changes nothing.
        val restoredSecrets = if (passphrase != null) {
            root.optJSONObject("encryptedSecrets")?.let { openSecrets(it, passphrase) }.orEmpty()
        } else emptyMap()

        val version = root.optInt("version", 1)
        // minCompatVersion declares the *minimum* app backup-format version needed to safely
        // import this file.  If minCompatVersion is absent, assume it equals version (old
        // backups that predate this field are version 1 and this build supports version 1).
        val minCompat = root.optInt("minCompatVersion", version)
        val appBackupVersion = BACKUP_VERSION
        if (minCompat > appBackupVersion) {
            throw IllegalArgumentException(
                "This backup requires a newer version of Heidrun (backup minCompatVersion=$minCompat, app supports up to $appBackupVersion). Please update the app."
            )
        }
        // version > appBackupVersion but minCompat <= appBackupVersion:
        // The backup has newer optional fields we don't know about yet.  Import proceeds
        // normally - unknown fields are silently ignored by all the optXxx() parse calls.

        val settingsJson = root.optJSONObject("settings")
        val networksJson = root.optJSONArray("networks")
        val channelPrefsJson = root.optJSONObject("channelPrefs")

        val orphanedIds = mutableSetOf<String>()
        val orphanedCertIds = mutableMapOf<String, String>()
        // Cleartext passwords that arrived in the backup JSON. These must be moved into
        // SecretStore explicitly because [toNetworksJson] does not persist password fields
        // (passwords live in EncryptedSharedPreferences, not in the DataStore JSON), so a
        // v1-format backup whose JSON still has `serverPassword` / `saslPassword` would
        // otherwise drop those passwords on the floor when we re-serialise.
        val pendingServerPasswords = mutableMapOf<String, String>()  // id → cleartext
        val pendingSaslPasswords = mutableMapOf<String, String>()    // id → cleartext

        var restoredNetworkIds: Set<String> = emptySet()
        // Networks the backup keeps but points somewhere else, whose passwords stay behind.
        val movedIds = mutableSetOf<String>()
        var runCommands: List<String> = emptyList()
        val renamed = mutableListOf<String>()
        editStore { prefs ->
            renamed.clear()
            if (settingsJson != null) {
                val restoredSettings = parseSettings(settingsJson.toString())
                prefs[Keys.SETTINGS_JSON] = toSettingsJson(restoredSettings).toString()
            }
            if (channelPrefsJson != null) {
                prefs[Keys.CHANNEL_PREFS_JSON] = ChannelPrefsCodec.encode(ChannelPrefsCodec.decode(channelPrefsJson.toString()))
            }
            if (networksJson != null) {
                val oldNetworks = parseNetworks(prefs[Keys.NETWORKS_JSON])
                // The encrypted commands, when the passphrase opened them; a backup made
                // without one leaves them out, to be added again in each network's settings.
                val restoredNetworks = parseNetworks(networksJson.toString()).map(KnownNetworks::withoutUnusableTls).map { n ->
                    // The hostname check's one-time grace is for a network in use from before
                    // the check, never one from a file: an older backup, as one without the key
                    // reads, would arm it again for whatever server the file names.
                    n.copy(tlsHostnameGrace = false)
                }.map { n ->
                    val sec = restoredSecrets[n.id] ?: return@map n
                    n.copy(
                        serviceAuthCommand = sec.serviceAuth ?: n.serviceAuthCommand,
                        autoCommandsText = sec.autoCommands ?: n.autoCommandsText,
                        autoJoin = sec.channelKeys?.let { keys ->
                            n.autoJoin.map { c -> keys[c.channel]?.let { k -> c.copy(key = k) } ?: c }
                        } ?: n.autoJoin,
                    )
                }.map { n ->
                    // A channel the backup gives no key keeps the one you have, as your passwords
                    // stay, unless the backup points the network somewhere else.
                    val old = oldNetworks.firstOrNull { it.id == n.id }?.takeIf { endpoint(it) == endpoint(n) } ?: return@map n
                    n.copy(autoJoin = n.autoJoin.map { c ->
                        if (!c.key.isNullOrBlank()) c
                        else old.autoJoin.firstOrNull { it.channel.equals(c.channel, ignoreCase = true) }?.key?.let { c.copy(key = it) } ?: c
                    })
                }.let { nets ->
                    // Logs and notification channels are kept by name, so two networks of one
                    // name, as a backup from before that was refused can hold, would share them:
                    // a later one gets a name of its own.
                    val names = mutableListOf<String>()
                    nets.map { n ->
                        val name = nameOfItsOwn(n.name, names)
                        names += name
                        if (name == n.name) n else n.copy(name = name).also { renamed += name }
                    }
                }
                runCommands = restoredNetworks
                    .filter { !it.serviceAuthCommand.isNullOrBlank() || it.autoCommandsText.isNotBlank() }
                    .map { it.name }

                // Refuse to replace a non-empty network list with an empty one. This guards
                // against importing a backup that was malformed or settings-only — losing
                // every configured network in one tap with no undo would be devastating, and
                // a backup that legitimately contains zero networks is a non-use case (you
                // would just delete networks manually instead of round-tripping a file).
                // The user can still wipe networks manually via Settings > Reset.
                if (oldNetworks.isNotEmpty() && restoredNetworks.isEmpty()) {
                    throw IllegalArgumentException(ctx.getString(fail.terrible.dev.heidrun.R.string.backup_no_networks))
                }

                // Capture any cleartext passwords that came in via legacy v1/v2 backups so
                // we can route them into SecretStore after the DataStore edit commits.
                // NB: parseNetworks deliberately returns saslPassword=null (and serverPassword
                // gets stripped by toNetworksJson on the way out), so we read these fields
                // straight from the source JSON rather than via the parsed NetworkProfile.
                val rawArr = try { JSONArray(networksJson.toString()) } catch (_: Throwable) { JSONArray() }
                for (i in 0 until rawArr.length()) {
                    val o = rawArr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    o.optString("serverPassword", "").takeIf { it.isNotBlank() }
                        ?.let { pendingServerPasswords[id] = it }
                    o.optString("saslPassword", "").takeIf { it.isNotBlank() }
                        ?.let { pendingSaslPasswords[id] = it }
                }

                val oldIds = oldNetworks.map { it.id }.toSet()
                val oldById = oldNetworks.associateBy { it.id }
                for (n in restoredNetworks) {
                    val old = oldById[n.id] ?: continue
                    if (endpoint(old) != endpoint(n)) movedIds += n.id
                }
                val newIds = restoredNetworks.map { it.id }.toSet()
                restoredNetworkIds = newIds
                orphanedIds.addAll(oldIds - newIds)
                // A certificate file a restored profile still names stays.
                val keptCerts = restoredNetworks.mapNotNull { it.tlsClientCertId }.toSet()
                for (id in oldIds - newIds) {
                    oldById[id]?.tlsClientCertId?.takeIf { it !in keptCerts }?.let { orphanedCertIds[id] = it }
                }
                prefs[Keys.NETWORKS_JSON] = toNetworksJson(restoredNetworks).toString()
            }
        }

        // Write to SecretStore *after* the DataStore edit so a SecretStore failure doesn't
        // leave the JSON pointing at non-existent secrets. SecretStore writes are individual
        // EncryptedSharedPreferences puts; if any one fails the others still take effect,
        // and the user can re-enter that one password manually.
        // The passwords you have for a network go only where you sent them: a backup moving it
        // to another server, port, TLS or proxy, as one someone else made could, gets none of
        // them. Its own, when it has them, are written next.
        for (id in movedIds) {
            runCatching { secretStore.clearSaslPassword(id) }
            runCatching { secretStore.clearServerPassword(id) }
            runCatching { secretStore.clearProxyPassword(id) }
            runCatching { secretStore.clearNickServPassword(id) }
            // Nor its ECDSA login key: that server could pass on the real network's challenge
            // and log in as you with the answer.
            runCatching { fail.terrible.dev.heidrun.SaslEcdsaKeys.delete(id) }
        }
        for ((id, pw) in pendingServerPasswords) runCatching { secretStore.setServerPassword(id, pw) }
        for ((id, pw) in pendingSaslPasswords) runCatching { secretStore.setSaslPassword(id, pw) }
        for ((id, sec) in restoredSecrets) {
            if (id !in restoredNetworkIds) continue
            sec.server?.let { pw -> runCatching { secretStore.setServerPassword(id, pw) } }
            sec.sasl?.let { pw -> runCatching { secretStore.setSaslPassword(id, pw) } }
            sec.proxy?.let { pw -> runCatching { secretStore.setProxyPassword(id, pw) } }
            sec.nickServ?.let { pw -> runCatching { secretStore.setNickServPassword(id, pw) } }
        }

        val passwordsRestored = restoredSecrets.isNotEmpty() || pendingServerPasswords.isNotEmpty() || pendingSaslPasswords.isNotEmpty()
        return ImportResult(orphanedIds, passwordsRestored, runCommands, orphanedCertIds, renamed.toList())
    }

    // Flap detection state: a JSON object mapping netId to the epoch ms when it was paused.

    private fun flapKey() = stringPreferencesKey("flap_paused_v2_json")

    /**
     * The map of netId → pausedAtMs as saved, after every write before this: read in the store's
     * own update, changing nothing, as a plain read can run beside a write and miss what's there.
     */
    suspend fun readFlapPaused(): Map<String, Long> =
        parseFlapJson(withContext(storeLane) { store.updateData { it } }[flapKey()])

    /** Persist the full flap-paused map atomically. */
    suspend fun writeFlapPaused(map: Map<String, Long>) {
        editStore { prefs ->
            prefs[flapKey()] = toFlapJson(map)
        }
    }

    private fun parseFlapJson(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            buildMap {
                for (key in obj.keys()) {
                    val v = obj.optLong(key, -1L)
                    if (v > 0) put(key, v)
                }
            }
        } catch (_: Throwable) { emptyMap() }
    }

    private fun toFlapJson(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    // ---- IRCv3 STS policy persistence ----
    // Keyed by lowercased hostname. JSON shape: {"irc.example.org":{"p":6697,"e":1730000000000}}
    // ("p" omitted when the policy was only ever seen over TLS). Stored outside
    // networks_json because a policy belongs to a HOST, not a profile: two profiles
    // pointing at the same server share one policy, and deleting a profile must not
    // erase the host's policy.

    private fun ownMetadataKey() = stringPreferencesKey("metadata_own_v1_json")

    /**
     * The user's own metadata values, keyed by network id then metadata key. Re-applied
     * on connect so they survive reconnects even on servers that don't persist them.
     */
    suspend fun readOwnMetadata(): Map<String, Map<String, String>> {
        return store.data.map { prefs -> parseOwnMetadataJson(prefs[ownMetadataKey()]) }.first()
    }

    suspend fun writeOwnMetadata(map: Map<String, Map<String, String>>) {
        editStore { prefs -> prefs[ownMetadataKey()] = toOwnMetadataJson(map) }
    }

    private fun parseOwnMetadataJson(json: String?): Map<String, Map<String, String>> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            buildMap {
                for (netId in obj.keys()) {
                    val inner = obj.optJSONObject(netId) ?: continue
                    val keys = buildMap<String, String> {
                        for (k in inner.keys()) inner.optString(k, "").takeIf { it.isNotEmpty() }?.let { put(k, it) }
                    }
                    if (keys.isNotEmpty()) put(netId, keys)
                }
            }
        } catch (_: Throwable) { emptyMap() }
    }

    private fun toOwnMetadataJson(map: Map<String, Map<String, String>>): String {
        val obj = JSONObject()
        map.forEach { (netId, keys) ->
            if (keys.isNotEmpty()) {
                val inner = JSONObject()
                keys.forEach { (k, v) -> inner.put(k, v) }
                obj.put(netId, inner)
            }
        }
        return obj.toString()
    }

    private fun stsKey() = stringPreferencesKey("sts_policies_v1_json")

    suspend fun readStsPolicies(): Map<String, fail.terrible.dev.heidrun.StsPolicyEntry> {
        return store.data.map { prefs ->
            parseStsJson(prefs[stsKey()])
        }.first()
    }

    /** Persist the full STS policy map atomically. */
    suspend fun writeStsPolicies(map: Map<String, fail.terrible.dev.heidrun.StsPolicyEntry>) {
        editStore { prefs ->
            prefs[stsKey()] = toStsJson(map)
        }
    }

    private fun parseStsJson(json: String?): Map<String, fail.terrible.dev.heidrun.StsPolicyEntry> {
        if (json.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(json)
            buildMap {
                for (key in obj.keys()) {
                    val entry = obj.optJSONObject(key) ?: continue
                    val expires = entry.optLong("e", -1L)
                    if (expires <= 0) continue
                    val port = entry.optInt("p", -1).takeIf { it in 1..65535 }
                    val duration = entry.optLong("d", 0L).coerceAtLeast(0L)
                    put(key, fail.terrible.dev.heidrun.StsPolicyEntry(port = port, expiresAtMs = expires, durationSec = duration))
                }
            }
        } catch (_: Throwable) { emptyMap() }
    }

    private fun toStsJson(map: Map<String, fail.terrible.dev.heidrun.StsPolicyEntry>): String {
        val obj = JSONObject()
        map.forEach { (host, e) ->
            val entry = JSONObject()
            e.port?.let { entry.put("p", it) }
            entry.put("e", e.expiresAtMs)
            if (e.durationSec > 0) entry.put("d", e.durationSec)
            obj.put(host, entry)
        }
        return obj.toString()
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK, MATRIX, TERMINAL, HIGH_CONTRAST_DARK, HIGH_CONTRAST_LIGHT }

data class AutoJoinChannel(val channel: String, val key: String? = null) {
    fun toLine(): String = if (key.isNullOrBlank()) channel else "$channel $key"
}

data class NetworkProfile(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val useTls: Boolean,
    // If true, allow insecure plaintext IRC connections (no TLS).
    val allowInsecurePlaintext: Boolean = false,
    val allowInvalidCerts: Boolean,
    val serverPassword: String? = null,

    // Optional TLS client certificate (PKCS#12) stored encrypted on-device.
    val tlsClientCertId: String? = null,
    val tlsClientCertLabel: String? = null,
    /**
     * Present a certificate generated for this network alone (see NetworkCertificates) when no
     * certificate is imported. Off until switched on, as in other clients; the network's server
     * buffer says so the first time it's presented.
     */
    val autoClientCert: Boolean = false,

    val nick: String,
    val altNick: String?,
    val username: String,
    val realname: String,

    val saslEnabled: Boolean,
    val saslMechanism: SaslMechanism,
    val saslAuthcid: String? = null,
    val saslPassword: String? = null,
    /** Quit before registering when SASL fails, so nothing is joined without the login (and its cloak). */
    val saslDisconnectOnFail: Boolean = true,

    val caps: CapPrefs,
    val autoJoin: List<AutoJoinChannel>,

    // Ignored nicknames and nick!user@host masks (case-insensitive match).
    val ignoredNicks: List<String> = emptyList(),

    /** What each ignore entry drops, keyed by [IgnoreRules.key]. Entries without types use [IgnoreRules.DEFAULT_TYPES]. */
    val ignoreLevels: Map<String, Set<IgnoreType>> = emptyMap(),

    /** Nicks watched with MONITOR on this network (the notify list). */
    val notifyList: List<String> = emptyList(),

    /**
     * Nicks whose DCC file offers are accepted without prompting on this network
     * (case-insensitive). Trust follows whoever holds the nick; see IrcViewModel.isDccAutoAccepted.
     */
    val dccAutoAcceptNicks: List<String> = emptyList(),

    /**
     * If true, genuine (non-transient) server/connection errors on this network are
     * surfaced as a system notification. Default false: errors are shown in the server
     * buffer but do not raise a notification, so a flapping link or a one-off server
     * gripe doesn't ping the user. Transient blips (connect-retry, read-timeout, etc.)
     * never notify regardless of this flag.
     */
    val notifyOnErrors: Boolean = false,

    /**
     * What this network reads aloud, for its buffers without a choice of their own: all
     * messages, only mentions, or nothing. Null follows the app setting.
     */
    val speech: ChannelSpeech? = null,

    /**
     * Sender masks that never highlight or notify on this network; their messages still appear.
     * Each entry matches the nick case-insensitively as a plain nick, an IRC glob (`*`, `?`) or a
     * /regex/. Invalid regexes are ignored.
     */
    val highlightIgnoreMasks: List<String> = emptyList(),

    // If enabled, the app will attempt to auto-connect this network on startup.
    val autoConnect: Boolean = false,

    // If enabled, the app will retry connections for this network when disconnected.
    val autoReconnect: Boolean = true,

    // Post-connect commands
    /** User modes to set once connected, "+x" or "-w+R"; blank for none. */
    val connectModes: String = "",
    val autoCommandDelaySeconds: Int = 0,
    val serviceAuthCommand: String? = null,
    /** The NickServ password: kept in SecretStore, never in the networks JSON; loaded here for the editor. */
    val nickServPassword: String? = null,
    /**
     * Send [serviceAuthCommand] again when NickServ asks you to identify after connecting; null for
     * the usual, on except through a bouncer, whose own module (ZNC's nickserv) can do it there.
     */
    val identifyAgain: Boolean? = null,
    /** The account service's nick where it isn't NickServ, as ZNC's NickServName; blank for NickServ. */
    val nickServName: String = "",
    /**
     * The services' user@host, or host, that NickServ is answered from; blank to trust the NickServ that first speaks after connecting.
     */
    val nickServHost: String = "",
    val autoCommandsText: String = "",

    /**
     * Character encoding for this network.
     * - "auto" = try UTF-8, auto-detect non-UTF-8 encodings
     * - Or explicit: "UTF-8", "windows-1251", "ISO-8859-1", etc.
     */
    val encoding: String = "auto",
    /** How fast lines go to this network's server when many are sent at once. */
    val sendPace: fail.terrible.dev.heidrun.SendPace = fail.terrible.dev.heidrun.SendPace.USUAL,

    /** Sort position in the network list. Lower = higher in list. */
    val sortOrder: Int = 0,

    /** If true, this network is pinned to the top of the sorted list (above non-favourites). */
    val isFavourite: Boolean = false,

    /**
     * If true, this network appears in the buffer drawer / channel switcher. Default true so
     * app updates never silently hide a user's existing or edited networks. The shipped preset
     * networks are seeded false (except Stormux, for support) so they don't clog the switcher out of the box;
     * the network you're actively viewing is always shown regardless of this flag.
     */
    val showInSidebar: Boolean = true,

    /**
     * If true, this connection goes through a bouncer (ZNC, soju, etc).
     * Effects:
     * - Auto-join is skipped (bouncer keeps you joined server-side)
     * - MOTD is never suppressed (bouncer MOTD contains useful status info)
     * - znc.in/server-time-iso and znc.in/playback CAPs are requested
     */
    val isBouncer: Boolean = false,
    /**
     * Which bouncer protocol family this profile targets. Drives the username/network/clientId
     * assembly in [fail.terrible.dev.heidrun.IrcConfig.effectiveAuthIdentity]. See [fail.terrible.dev.heidrun.BouncerKind]
     * for the per-kind syntax. Default NONE = direct connection, no bouncer munging.
     */
    val bouncerKind: fail.terrible.dev.heidrun.BouncerKind = fail.terrible.dev.heidrun.BouncerKind.NONE,
    /**
     * The upstream network name on the bouncer (e.g. "libera", "oftc"). Composed into the
     * auth identity per [bouncerKind]. Leave null when this profile points at a direct
     * IRCd or at a bouncer's default upstream.
     */
    val bouncerNetworkName: String? = null,
    /**
     * The soju netid of [bouncerNetworkName], which survives a rename on the bouncer. Lets a
     * renamed network be followed. Null when unknown or not soju.
     */
    val bouncerNetworkId: String? = null,
    /**
     * Per-client identifier for bouncers that support per-client buffers (ZNC clientbuffer,
     * soju per-client history). Short opaque string, typically a device name like "phone"
     * or "desktop". Leave null to share a single buffer across all clients.
     */
    val bouncerClientId: String? = null,
    /** How ZNC's playback module is used for this network. */
    val zncPlayback: fail.terrible.dev.heidrun.ZncPlayback = fail.terrible.dev.heidrun.ZncPlayback.MISSED,
    /** Clear ZNC's copy of each buffer once it's been played here. */
    val zncClearAfterPlayback: Boolean = false,
    /** On soju, share buffer mutes with its other clients. */
    val sojuShareMutes: Boolean = true,
    /** On soju, share pinned buffers with its other clients. */
    val sojuSharePins: Boolean = true,
    /** How Set up push notifications last set up ZNC's push module for this network. */
    val zncPushMode: fail.terrible.dev.heidrun.ZncPushMode = fail.terrible.dev.heidrun.ZncPushMode.NONE,
    /**
     * Primary TOFU fingerprint (SHA-256, colon-separated hex). Null until learned on the first
     * connect with [allowInvalidCerts]; once set, a different certificate aborts the connection.
     * With [tlsTofuFingerprints] it forms the accepted set.
     */
    val tlsTofuFingerprint: String? = null,
    /**
     * Additional accepted TOFU fingerprints, for round-robin hosts where each server has its own
     * certificate. Filled by "Trust this server too"; "Reset & re-pin" replaces the primary and
     * clears this set.
     */
    val tlsTofuFingerprints: Set<String> = emptySet(),
    /**
     * Has registered on this host and port at least once. Until then, a host that can't be
     * reached halts reconnecting instead of retrying. Editing the host or port clears it.
     */
    val hasConnected: Boolean = false,

    /**
     * Certificate identities (SAN dNSNames, SAN IP addresses, and the subject CN) the user has
     * accepted for this profile after a hostname mismatch, lowercased. A connection is allowed
     * when the peer certificate's identity set is a subset of this one.
     */
    val tlsAcceptedIdentities: Set<String> = emptySet(),

    /**
     * One-time upgrade grace for the hostname check: consumed on the first mismatch, cleared on
     * the first successful connect. Profiles written before the check existed default to true on
     * load; profiles created since default to false.
     */
    val tlsHostnameGrace: Boolean = false,

    /**
     * The network has an Off-the-Record key of its own, so its fingerprint can't link you to
     * another network. Profiles written before keys were per network default to false on load,
     * and keep the key they shared, unless none was ever made; profiles created since default to
     * true. See [fail.terrible.dev.heidrun.crypto.OtrSecretKeyStore.keyPair].
     */
    val otrOwnKey: Boolean = true,

    /**
     * SOCKS proxy for this network; NONE connects directly. SOCKS5 and SOCKS4A resolve the
     * destination at the proxy (needed for .onion, and it keeps the hostname out of local DNS).
     * Credentials are SOCKS5 user/pass; SOCKS4A sends the username as USERID.
     */
    val proxyType: fail.terrible.dev.heidrun.connection.ProxyType = fail.terrible.dev.heidrun.connection.ProxyType.NONE,
    val proxyHost: String = "",
    val proxyPort: Int = fail.terrible.dev.heidrun.connection.ProxyConfig.TOR_ORBOT_PORT,
    val proxyUsername: String? = null,
    val proxyPassword: String? = null,
) {
    fun toIrcConfig(
        saslPasswordOverride: String? = null,
        serverPasswordOverride: String? = null,
        proxyPasswordOverride: String? = null,
        tlsClientCert: fail.terrible.dev.heidrun.TlsClientCert? = null
    ): fail.terrible.dev.heidrun.IrcConfig {
        val effectivePassword = saslPasswordOverride ?: saslPassword
        val sasl = if (!saslEnabled) SaslConfig.Disabled else SaslConfig.Enabled(
            mechanism = saslMechanism,
            authcid = saslAuthcid,
            password = if (saslMechanism == SaslMechanism.EXTERNAL || saslMechanism == SaslMechanism.ECDSA_NIST256P_CHALLENGE) null else effectivePassword
        )
        return fail.terrible.dev.heidrun.IrcConfig(
            host = host,
            port = port,
            useTls = useTls,
            allowInvalidCerts = allowInvalidCerts,
            // One word each, as a space would split the line they go in: as saved before the form
            // joined them.
            nick = nick.ircWord(),
            altNick = altNick?.ircWord()?.takeIf { it.isNotEmpty() },
            username = username.ircWord(),
            realname = realname,
            serverPassword = serverPasswordOverride ?: serverPassword,
            sasl = sasl,
            saslDisconnectOnFail = saslDisconnectOnFail,
            clientCert = tlsClientCert,
            capPrefs = caps,
            autoJoin = autoJoin,
            encoding = encoding,
            sendPace = sendPace,
            isBouncer = isBouncer,
            nickServ = nickServName.trim().ifBlank { "NickServ" },
            bouncerKind = bouncerKind,
            bouncerNetworkName = bouncerNetworkName?.takeIf { it.isNotBlank() },
            bouncerClientId = bouncerClientId?.takeIf { it.isNotBlank() },
            zncPlayback = zncPlayback,
            zncClearAfterPlayback = zncClearAfterPlayback,
            sojuShareMutes = sojuShareMutes,
            sojuSharePins = sojuSharePins,
            tlsTofuFingerprint = tlsTofuFingerprint,
            tlsTofuFingerprints = tlsTofuFingerprints,
            tlsAcceptedIdentities = tlsAcceptedIdentities,
            proxy = fail.terrible.dev.heidrun.connection.ProxyConfig(
                type = proxyType,
                host = proxyHost,
                port = proxyPort,
                username = proxyUsername?.takeIf { it.isNotEmpty() },
                password = (proxyPasswordOverride ?: proxyPassword)?.takeIf { it.isNotEmpty() },
            ),
        )
    }
}

/** [this] as one word, as a nick or username must be: spaces inside it become underscores. */
internal fun String.ircWord(): String = trim().replace(Regex("\\s+"), "_")
