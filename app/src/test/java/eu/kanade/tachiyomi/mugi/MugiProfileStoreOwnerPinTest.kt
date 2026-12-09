package eu.kanade.tachiyomi.mugi

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Owner PIN creation end to end on the real store (on the JVM the Keystore isn't available, so the store uses its
 * salted-hash fallback, as it does on phones without a usable Keystore). "Restart" = a fresh read of the same file.
 */
class MugiProfileStoreOwnerPinTest {
    private val file = MemPrefs()
    private val context: Context = mockk<Context>().also { c ->
        every { c.applicationContext } returns c
        every { c.getSharedPreferences(any(), any()) } returns file
    }

    @Test
    fun ownerPinSavedCheckedAndKeptAfterRestart() {
        val s = MugiProfileStore
        assertFalse(s.profiles(context).first().hasPin)
        s.setPin(context, MugiProfileStore.OWNER_ID, "2468")
        // a fresh read (what the app does after a restart) still has it
        val owner = s.profiles(context).first()
        assertEquals(MugiProfileStore.Kind.OWNER, owner.kind)
        assertTrue(owner.hasPin)
        assertTrue(s.checkPin(context, MugiProfileStore.OWNER_ID, "2468"))
        assertFalse(s.checkPin(context, MugiProfileStore.OWNER_ID, "1357"))
    }

    @Test
    fun profileCanBeAddedAfterOwnerPinAndNothingIsLost() {
        val s = MugiProfileStore
        s.setPin(context, MugiProfileStore.OWNER_ID, "2468")
        val added = s.create(context, "Sam", "#FFFFFF", MugiProfileStore.Kind.ADULT)
        s.setPin(context, added.id, "1111")
        val all = s.profiles(context)
        assertEquals(2, all.size)
        assertTrue(all.first().hasPin) // owner PIN kept when another profile is added
        assertTrue(s.checkPin(context, added.id, "1111"))
    }

    @Test
    fun profilesSavedByR645AreReadUnchanged() {
        // the r645 format: owner without a PIN plus one adult profile
        file.edit().putString(
            "profiles",
            """[{"id":"owner","name":"Jose","color":"#7DD3FC","kind":"OWNER","pin":"","salt":"","adult":true},""" +
                """{"id":"abc","name":"Ana","color":"#FFFFFF","kind":"ADULT","pin":"","salt":"","adult":false}]""",
        ).commit()
        val all = MugiProfileStore.profiles(context)
        assertEquals(listOf("Jose", "Ana"), all.map { it.name })
        MugiProfileStore.setPin(context, MugiProfileStore.OWNER_ID, "9753")
        assertEquals(listOf("Jose", "Ana"), MugiProfileStore.profiles(context).map { it.name })
        assertTrue(MugiProfileStore.checkPin(context, MugiProfileStore.OWNER_ID, "9753"))
    }

    @Test
    fun recoveryCodeResetsTheOwnerPin() {
        val s = MugiProfileStore
        s.setPin(context, MugiProfileStore.OWNER_ID, "2468")
        val code = s.createRecoveryCode(context)
        assertTrue(s.hasRecoveryCode(context))
        assertTrue(s.recoverOwner(context, code, "1357"))
        assertTrue(s.checkPin(context, MugiProfileStore.OWNER_ID, "1357"))
    }
}

/** In-memory SharedPreferences (commit and apply both write at once). */
private class MemPrefs : SharedPreferences {
    private val map = HashMap<String, Any?>()
    override fun getAll(): MutableMap<String, *> = HashMap(map)
    override fun getString(key: String, defValue: String?) = map[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = map[key] as? MutableSet<String> ?: defValues
    override fun getInt(key: String, defValue: Int) = map[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long) = map[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float) = map[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = map[key] as? Boolean ?: defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        val pending = HashMap<String, Any?>()
        val removed = HashSet<String>()
        var clear = false
        override fun putString(k: String, v: String?) = apply { pending[k] = v }
        override fun putStringSet(k: String, v: MutableSet<String>?) = apply { pending[k] = v }
        override fun putInt(k: String, v: Int) = apply { pending[k] = v }
        override fun putLong(k: String, v: Long) = apply { pending[k] = v }
        override fun putFloat(k: String, v: Float) = apply { pending[k] = v }
        override fun putBoolean(k: String, v: Boolean) = apply { pending[k] = v }
        override fun remove(k: String) = apply { removed += k }
        override fun clear() = apply { clear = true }
        override fun commit(): Boolean { write(); return true }
        override fun apply() { write() }
        private fun write() {
            if (clear) map.clear()
            removed.forEach { map.remove(it) }
            map.putAll(pending)
        }
    }
}
