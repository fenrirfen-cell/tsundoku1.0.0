package eu.kanade.tachiyomi.mugi

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * MugiVerse local profiles, kept on this phone (no account needed, works offline).
 *
 * The owner profile is the person who already uses the app: its Read library is the existing
 * `tachiyomi.db` and its Read settings the existing default preferences, so nothing is moved or
 * copied when profiles start. Every other profile gets its own database file and its own settings
 * file. The choice of database is made when the app process starts; switching profile restarts
 * the app (agreed for the first version), so one process never mixes two profiles' data.
 */
object MugiProfileStore {

    const val OWNER_ID = "owner"

    enum class Kind { OWNER, ADULT, KIDS }

    data class Profile(
        val id: String,
        val name: String,
        val colorHex: String,
        val kind: Kind,
        /** Salted SHA-256 of the PIN, or null when the profile has no PIN. */
        val pinHash: String? = null,
        val pinSalt: String? = null,
        /** Adult-only sources shown for this profile (owner PIN to turn on; never for Kids). */
        val adultContent: Boolean = false,
    ) {
        val hasPin: Boolean get() = pinHash != null
    }

    private const val FILE = "mugi_profiles"
    private const val KEY_LIST = "profiles"
    private const val KEY_ACTIVE = "active_id"
    private const val KEY_FAILS = "pin_fails"
    private const val KEY_LOCK_UNTIL = "pin_lock_until"
    private const val KEY_WELCOMED = "welcomed"
    private const val KEY_RECOVERY = "owner_recovery"
    private const val KEY_RECOVERY_SALT = "owner_recovery_salt"
    private const val KEYSTORE_ALIAS = "mugi_profile_pins"
    private const val V2 = "k2:"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** All profiles; the owner is always first (created on first use, named "You"). */
    fun profiles(context: Context): List<Profile> {
        val raw = prefs(context).getString(KEY_LIST, null)
        val list = runCatching {
            val arr = JSONArray(raw ?: "[]")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Profile(
                    id = o.getString("id"),
                    name = o.optString("name", "Profile"),
                    colorHex = o.optString("color", "#7DD3FC"),
                    kind = runCatching { Kind.valueOf(o.optString("kind", "ADULT")) }.getOrDefault(Kind.ADULT),
                    pinHash = o.optString("pin", "").ifBlank { null },
                    pinSalt = o.optString("salt", "").ifBlank { null },
                    adultContent = o.optBoolean("adult", false),
                )
            }
        }.getOrDefault(emptyList())
        val owner = list.firstOrNull { it.id == OWNER_ID } ?: Profile(OWNER_ID, "You", "#6FB24A", Kind.OWNER)
        // the owner is never limited by Safe Browse (it is for Kids and the other profiles)
        return listOf(owner.copy(kind = Kind.OWNER, adultContent = true)) + list.filter { it.id != OWNER_ID }
            .map { if (it.kind == Kind.KIDS) it.copy(adultContent = false) else it }
    }

    private fun save(context: Context, list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("color", p.colorHex)
                    .put("kind", p.kind.name)
                    .put("pin", p.pinHash ?: "")
                    .put("salt", p.pinSalt ?: "")
                    .put("adult", p.adultContent && p.kind != Kind.KIDS),
            )
        }
        // commit (not apply): the restart that follows a switch must see this
        prefs(context).edit().putString(KEY_LIST, arr.toString()).commit()
    }

    /** The profile this app process runs as (decided at start). */
    /**
     * The profile this app process belongs to. Read once and then fixed for the life of the process:
     * the database, settings and folders are opened for it at start, and switching profile restarts
     * the app. So even in the moment between saving a new choice and the restart, every read and
     * write (jobs included) still goes to the profile the process was started for, never the next one.
     */
    @Volatile private var processProfile: String? = null

    fun activeId(context: Context): String =
        processProfile ?: synchronized(this) {
            processProfile ?: (prefs(context).getString(KEY_ACTIVE, OWNER_ID) ?: OWNER_ID).also { processProfile = it }
        }

    /** The profile chosen to open next (may differ from [activeId] until the app restarts). */
    fun chosenId(context: Context): String = prefs(context).getString(KEY_ACTIVE, OWNER_ID) ?: OWNER_ID

    fun setActive(context: Context, id: String) {
        prefs(context).edit().putString(KEY_ACTIVE, id).commit()
    }

    fun active(context: Context): Profile = profiles(context).let { all -> all.firstOrNull { it.id == activeId(context) } ?: all.first() }

    /** Read library file for a profile: the owner keeps the existing file. */
    fun databaseName(id: String): String = if (id == OWNER_ID) "tachiyomi.db" else "tachiyomi-p-$id.db"

    /**
     * Settings files that belong to one profile (plugin repositories, installed lists, trust):
     * the owner keeps the existing file, every other profile gets "<base>_p_<id>".
     */
    fun scopedPrefsName(context: Context, base: String): String = scopedPrefsName(activeId(context), base)

    fun scopedPrefsName(id: String, base: String): String = if (id == OWNER_ID) base else "${base}_p_$id"

    /** The same settings file for every profile on the phone (to check what others still use). */
    fun allScopedPrefsNames(context: Context, base: String): List<String> = profiles(context).map { scopedPrefsName(it.id, base) }

    private val SCOPED_BASES = listOf("fenrir_aniyomi", "fenrir_cloudstream", "fenrir_anidrama", "mugi_voyage", "mugi_vault") +
        MugiProfileData.ALL_SCOPED

    /** Read settings file for a profile, or null for the owner (the existing default settings). */
    fun preferencesName(id: String): String? = if (id == OWNER_ID) null else "profile-${id}_preferences"

    fun create(context: Context, name: String, colorHex: String, kind: Kind): Profile {
        require(kind != Kind.OWNER) { "There is only one owner" }
        // never the id of a removed profile (its downloads folder is kept) or any id still in use
        val taken = profiles(context).map { it.id }.toSet() + retiredIds(context)
        var id: String
        do {
            id = buildString { repeat(10) { append("abcdefghijkmnpqrstuvwxyz23456789"[SecureRandom().nextInt(32)]) } }
        } while (!idIsFree(id, taken) || context.getDatabasePath(databaseName(id)).exists())
        val profile = Profile(id, name.trim().ifBlank { "Profile" }.take(24), colorHex, kind)
        save(context, profiles(context) + profile)
        return profile
    }

    fun rename(context: Context, id: String, name: String, colorHex: String) {
        save(context, profiles(context).map { if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }.take(24), colorHex = colorHex) else it })
    }

    /** Adult-only sources for one profile. Kids profiles can never have them. */
    fun setAdultContent(context: Context, id: String, on: Boolean) {
        save(context, profiles(context).map { if (it.id == id) it.copy(adultContent = on && it.kind != Kind.KIDS) else it })
    }

    val Profile.isKids: Boolean get() = kind == Kind.KIDS

    fun hasKids(context: Context): Boolean = profiles(context).any { it.kind == Kind.KIDS }

    /**
     * True on a fresh install that hasn't been set up yet (welcome screen). People updating from an
     * older version already have data, so they skip it.
     */
    fun needsWelcome(context: Context): Boolean {
        val prefs = prefs(context)
        if (prefs.getBoolean(KEY_WELCOMED, false) || prefs.contains(KEY_LIST)) return false
        @Suppress("DEPRECATION")
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() ?: return false
        // never updated since it was installed (an update from an older version always changes lastUpdateTime)
        val fresh = info.firstInstallTime == info.lastUpdateTime
        if (!fresh) prefs.edit().putBoolean(KEY_WELCOMED, true).apply()
        return fresh
    }

    fun finishWelcome(context: Context, ownerName: String, colorHex: String) {
        save(context, listOf(profiles(context).first().copy(name = ownerName.trim().ifBlank { "You" }.take(24), colorHex = colorHex)) + profiles(context).drop(1))
        prefs(context).edit().putBoolean(KEY_WELCOMED, true).commit()
    }

    /** Removes a profile and its Read library and settings. The owner can't be removed. */
    private const val KEY_RETIRED = "retired_ids"

    fun retiredIds(context: Context): Set<String> = prefs(context).getStringSet(KEY_RETIRED, emptySet()).orEmpty()

    /** Pure rule (tested): a new profile id must not match a current or removed profile. */
    fun idIsFree(id: String, taken: Set<String>): Boolean = id != OWNER_ID && id !in taken

    fun delete(context: Context, id: String) {
        require(id != OWNER_ID) { "The owner profile can't be removed" }
        // the running profile's database is open: switch to another profile first
        require(id != activeId(context)) { "Switch to another profile before removing this one" }
        prefs(context).edit().putStringSet(KEY_RETIRED, retiredIds(context) + id).commit()
        save(context, profiles(context).filter { it.id != id })
        if (chosenId(context) == id) setActive(context, OWNER_ID)
        val app = context.applicationContext
        app.deleteDatabase(databaseName(id))
        preferencesName(id)?.let { app.deleteSharedPreferences(it) }
        SCOPED_BASES.forEach { app.deleteSharedPreferences(scopedPrefsName(id, it)) }
        app.deleteDatabase(MugiProfileData.altDbName(id))
        // its downloads folder (profiles/p-<id>/downloads) is kept on purpose: files are never deleted here
    }

    /* ------------------------------------------------------------------ PINs */

    private fun hash(pin: String, salt: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + ":" + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * PINs are hashed with a key that lives in the Android Keystore (it never leaves the phone's
     * secure hardware where available), so a copied settings file can't be used to guess them.
     * Falls back to the plain salted hash only if the Keystore isn't usable on this phone.
     */
    private fun keystoreHash(pin: String, salt: String): String? = runCatching {
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val key = (ks.getKey(KEYSTORE_ALIAS, null) as? javax.crypto.SecretKey) ?: run {
            val gen = javax.crypto.KeyGenerator.getInstance(
                android.security.keystore.KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
                "AndroidKeyStore",
            )
            gen.init(
                android.security.keystore.KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    android.security.keystore.KeyProperties.PURPOSE_SIGN,
                ).build(),
            )
            gen.generateKey()
        }
        val mac = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(key) }
        V2 + mac.doFinal((salt + ":" + pin).toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun pinHash(pin: String, salt: String): String = keystoreHash(pin, salt) ?: hash(pin, salt)

    private fun pinMatches(p: Profile, pin: String): Boolean {
        val stored = p.pinHash ?: return true
        val salt = p.pinSalt.orEmpty()
        return if (stored.startsWith(V2)) keystoreHash(pin, salt) == stored else hash(pin, salt) == stored
    }

    fun setPin(context: Context, id: String, pin: String?) {
        save(
            context,
            profiles(context).map { p ->
                if (p.id != id) {
                    p
                } else if (pin.isNullOrBlank()) {
                    p.copy(pinHash = null, pinSalt = null)
                } else {
                    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                    p.copy(pinHash = pinHash(pin, salt), pinSalt = salt)
                }
            },
        )
    }

    /** Seconds to wait before another try (after 5 wrong PINs: 30 s, doubling up to 15 min). */
    fun lockedForSeconds(context: Context): Long =
        ((prefs(context).getLong(KEY_LOCK_UNTIL, 0L) - System.currentTimeMillis()) / 1000).coerceAtLeast(0)

    /** Checks a PIN with rate limiting. True when the profile has no PIN or the PIN is right. */
    fun checkPin(context: Context, id: String, pin: String): Boolean {
        val p = profiles(context).firstOrNull { it.id == id } ?: return false
        if (!p.hasPin) return true
        if (lockedForSeconds(context) > 0) return false
        val ok = pinMatches(p, pin)
        val prefs = prefs(context)
        if (ok) {
            prefs.edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
            // PINs saved by the first version move to the Keystore-backed hash on the next right try
            if (p.pinHash?.startsWith(V2) == false && keystoreHash(pin, p.pinSalt.orEmpty()) != null) setPin(context, id, pin)
        } else {
            registerFailure(context)
        }
        return ok
    }

    private fun registerFailure(context: Context) {
        val prefs = prefs(context)
        val fails = prefs.getInt(KEY_FAILS, 0) + 1
        val lock = if (fails >= 5) (30_000L shl (fails - 5).coerceAtMost(5)).coerceAtMost(15 * 60_000L) else 0L
        prefs.edit().putInt(KEY_FAILS, fails).putLong(KEY_LOCK_UNTIL, if (lock > 0) System.currentTimeMillis() + lock else 0L).apply()
    }

    /**
     * Owner PIN recovery. A one-time code is shown once when the owner PIN is set (the owner writes
     * it down); only its Keystore-backed hash is kept. Kids can't use it without the code, and wrong
     * codes count toward the same lockout as wrong PINs.
     */
    fun createRecoveryCode(context: Context): String {
        val alphabet = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        val raw = buildString { repeat(12) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
        val salt = ByteArray(16).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        prefs(context).edit()
            .putString(KEY_RECOVERY, pinHash(raw, salt))
            .putString(KEY_RECOVERY_SALT, salt)
            .commit()
        return raw.chunked(4).joinToString("-")
    }

    fun hasRecoveryCode(context: Context): Boolean = prefs(context).contains(KEY_RECOVERY)

    /** Sets a new owner PIN with the recovery code. The code is used up (a new one is made after). */
    fun recoverOwner(context: Context, code: String, newPin: String): Boolean {
        if (lockedForSeconds(context) > 0) return false
        val prefs = prefs(context)
        val stored = prefs.getString(KEY_RECOVERY, null) ?: return false
        val salt = prefs.getString(KEY_RECOVERY_SALT, null).orEmpty()
        val norm = code.uppercase().filter { it.isLetterOrDigit() }
        val ok = if (stored.startsWith(V2)) keystoreHash(norm, salt) == stored else hash(norm, salt) == stored
        if (!ok) {
            registerFailure(context)
            return false
        }
        setPin(context, OWNER_ID, newPin)
        prefs.edit().remove(KEY_RECOVERY).remove(KEY_RECOVERY_SALT)
            .putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).commit()
        return true
    }
}
