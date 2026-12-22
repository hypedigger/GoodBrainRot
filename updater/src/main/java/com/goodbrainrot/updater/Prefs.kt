package com.goodbrainrot.updater

import android.content.Context
import com.goodbrainrot.updater.core.Web

/** Source choisie et adresse du PC. Rien d'autre n'est retenu. */
object Prefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("source", Context.MODE_PRIVATE)

    fun usePc(ctx: Context) = p(ctx).getBoolean("pc", false)
    fun address(ctx: Context) = p(ctx).getString("address", "") ?: ""
    fun save(ctx: Context, pc: Boolean, address: String) = p(ctx).edit().putBoolean("pc", pc).putString("address", address.trim()).apply()

    /** Adresse de base des fichiers, ou null si l'adresse du PC manque. */
    fun base(ctx: Context): String? = if (usePc(ctx)) Web.pcBase(address(ctx)) else BuildConfig.GITHUB_BASE
}
