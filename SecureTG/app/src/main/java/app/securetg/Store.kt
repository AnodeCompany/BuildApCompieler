package app.securetg

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class ProxyCfg(val type: String, val host: String, val port: Int, val user: String, val pass: String, val secret: String)
data class Account(val id: String, val label: String, val dbKey: String, val proxy: ProxyCfg?)

/** Whole app state (API creds, PIN hash, accounts, per-account DB keys) is one blob encrypted by the Keystore key. */
class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "state.bin")
    var apiId = 0
    var apiHash = ""
    var pinSalt = ""
    var pinHash = ""
    var fails = 0
    val accounts = mutableListOf<Account>()

    init { load() }

    private fun load() {
        if (!file.exists()) return
        try {
            val j = JSONObject(String(Vault.decrypt(file.readBytes()), Charsets.UTF_8))
            apiId = j.optInt("apiId")
            apiHash = j.optString("apiHash")
            pinSalt = j.optString("pinSalt")
            pinHash = j.optString("pinHash")
            fails = j.optInt("fails")
            val arr = j.optJSONArray("accounts") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val a = arr.getJSONObject(i)
                val p = a.optJSONObject("proxy")
                val proxy = if (p == null) null else ProxyCfg(
                    p.getString("type"), p.getString("host"), p.getInt("port"),
                    p.optString("user"), p.optString("pass"), p.optString("secret")
                )
                accounts.add(Account(a.getString("id"), a.getString("label"), a.getString("dbKey"), proxy))
            }
        } catch (e: Exception) {
            // unreadable state: start clean
        }
    }

    fun save() {
        val j = JSONObject()
        j.put("apiId", apiId)
        j.put("apiHash", apiHash)
        j.put("pinSalt", pinSalt)
        j.put("pinHash", pinHash)
        j.put("fails", fails)
        val arr = JSONArray()
        for (a in accounts) {
            val o = JSONObject()
            o.put("id", a.id)
            o.put("label", a.label)
            o.put("dbKey", a.dbKey)
            val p = a.proxy
            if (p != null) {
                val po = JSONObject()
                po.put("type", p.type)
                po.put("host", p.host)
                po.put("port", p.port)
                po.put("user", p.user)
                po.put("pass", p.pass)
                po.put("secret", p.secret)
                o.put("proxy", po)
            }
            arr.put(o)
        }
        j.put("accounts", arr)
        val tmp = File(ctx.filesDir, "state.tmp")
        tmp.writeBytes(Vault.encrypt(j.toString().toByteArray(Charsets.UTF_8)))
        tmp.renameTo(file)
    }

    fun wipeAll() {
        for (d in listOf(ctx.filesDir, ctx.cacheDir, ctx.codeCacheDir)) {
            d.listFiles()?.forEach { it.deleteRecursively() }
        }
        ctx.externalCacheDir?.listFiles()?.forEach { it.deleteRecursively() }
        Vault.wipe()
    }

    companion object {
        fun hashPin(pin: String, salt: ByteArray): String {
            val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
            val h = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return Base64.encodeToString(h, Base64.NO_WRAP)
        }
    }
}
