package com.keyiflerolsun

import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import android.content.Context

@CloudstreamPlugin
class KisaDizilerPlugin: Plugin() {
    override fun load(context: Context) {
        AlanAdi.kur(context)
        // İki site var: ayarda hangisinin adresi değiştirilecek sorulur
        openSettings = { ctx ->
            android.app.AlertDialog.Builder(ctx)
                .setTitle("Kısa Diziler · site adresi")
                .setItems(arrayOf("Shortizle", "Mini Dizi İzle", "DramaDizim")) { _, i ->
                    AlanAdi.ayarEkrani(ctx, listOf(KisaDiziler.SHORTIZLE, KisaDiziler.MINIDIZI, KisaDiziler.DRAMADIZIM)[i])
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }
        registerMainAPI(KisaDiziler())
    }
}
