package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.R
import com.example.model.Place
import java.util.Locale

/**
 * Harici uygulamalarla veri paylaşımı ve navigasyon için Örtülü Intent (Implicit Intent)
 * çağrılarını merkezi olarak yöneten yardımcı nesne.
 */
object IntentHelper {

    /**
     * Activity olmayan bir Context (örn. Application Context) üzerinden çağrıldığında
     * AndroidRuntimeException oluşmaması için FLAG_ACTIVITY_NEW_TASK bayrağını ekler.
     */
    private fun Intent.withNewTaskIfNeeded(context: Context): Intent = apply {
        if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Örtülü Intent 1: "Yol Tarifi Al"
     * AndroidManifest.xml içindeki <queries> tanımıyla uyumlu biçimde önce Google Maps uygulamasını
     * `geo:` URI şemasıyla tetikler; cihazda yüklü değilse genel harita uygulamasına veya
     * web tarayıcı üzerinden Google Maps yol tarifi sayfasına zarifçe geçiş yapar.
     */
    fun openDirections(context: Context, place: Place) {
        val encodedLabel = Uri.encode(place.title)
        val geoUri = Uri.parse(
            String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                place.latitude,
                place.longitude,
                place.latitude,
                place.longitude,
                encodedLabel
            )
        )
        // Öncelikli olarak Google Maps paketini hedefleyen geo: intent'i hazırlanır.
        val googleMapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
        }.withNewTaskIfNeeded(context)
        val genericMapIntent = Intent(Intent.ACTION_VIEW, geoUri).withNewTaskIfNeeded(context)

        val launched = runCatching {
            if (googleMapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(googleMapsIntent)
            } else {
                context.startActivity(genericMapIntent)
            }
            true
        }.getOrElse { ex ->
            if (ex is ActivityNotFoundException) false else false
        }

        // Cihazda hiçbir yerel harita uygulaması yoksa tarayıcı üzerinden Google Maps açılır.
        if (!launched) {
            val webUri = Uri.parse(
                String.format(
                    Locale.US,
                    "https://www.google.com/maps/dir/?api=1&destination=%.6f,%.6f",
                    place.latitude,
                    place.longitude
                )
            )
            val webIntent = Intent(Intent.ACTION_VIEW, webUri).withNewTaskIfNeeded(context)
            runCatching { context.startActivity(webIntent) }.onFailure {
                Toast.makeText(context, R.string.detail_no_maps_app, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Örtülü Intent 2: "Paylaş" (Mekan Bilgisi Paylaşımı)
     * Mekanın adını, kategorisini, ortalama puanını, açık adresini ve Google Maps bağlantısını
     * `Intent.ACTION_SEND` (text/plain) ve sistem paylaşım seçicisi (Chooser) ile
     * WhatsApp, Telegram, E-posta gibi harici uygulamalara aktarır.
     */
    fun sharePlace(context: Context, place: Place, averageRating: Float) {
        val categoryLabel = context.getString(place.category.labelRes)
        val latStr = String.format(Locale.US, "%.6f", place.latitude)
        val lngStr = String.format(Locale.US, "%.6f", place.longitude)
        val shareText = context.getString(
            R.string.detail_share_template,
            place.title,
            categoryLabel,
            averageRating,
            place.address,
            latStr,
            lngStr
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, place.title)
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(sendIntent, context.getString(R.string.detail_share_chooser))
            .withNewTaskIfNeeded(context)
        context.startActivity(chooser)
    }

    /**
     * Örtülü Intent 3: "Konumumu Paylaş" (Canlı GPS Konumu Paylaşımı)
     * Kullanıcının güncel enlem/boylam bilgisini tıklanabilir Google Maps bağlantısına dönüştürerek
     * `Intent.ACTION_SEND` örtülü intent'i aracılığıyla harici mesajlaşma uygulamalarıyla paylaşır.
     */
    fun shareCurrentLocation(
        context: Context,
        latitude: Double,
        longitude: Double,
        displayName: String?
    ) {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        val sender = displayName?.takeIf { it.isNotBlank() } ?: context.getString(R.string.app_name)
        val shareText = context.getString(
            R.string.explore_share_location_template,
            sender,
            latStr,
            lngStr
        )

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.explore_share_location_title))
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        val chooser = Intent.createChooser(
            sendIntent,
            context.getString(R.string.explore_share_location_chooser)
        ).withNewTaskIfNeeded(context)
        context.startActivity(chooser)
    }
}
