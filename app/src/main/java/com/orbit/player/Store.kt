package com.orbit.player

import android.content.Context

/** Keeps the login on this phone only. */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("orbit", Context.MODE_PRIVATE)

    fun load(): Account? {
        val server = p.getString("server", null) ?: return null
        return Account(server, p.getString("user", "") ?: "", p.getString("pass", "") ?: "")
    }

    fun save(a: Account) {
        p.edit().putString("server", a.server).putString("user", a.user).putString("pass", a.pass).apply()
    }

    fun clear() {
        p.edit().clear().apply()
    }
}
