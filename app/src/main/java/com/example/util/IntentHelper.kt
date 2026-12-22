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
 * Encapsulates Implicit Intents (Örtülü Intent) for Directions, Place Sharing,
 * and Live GPS Location Sharing with external applications.
 */
object IntentHelper {

    private fun Intent.withNewTaskIfNeeded(context: Context): Intent = apply {
        if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Implicit Intent 1: "Yol Tarifi Al"
     * Triggers Google Maps (or any installed navigation app) using a geo: URI,
     * falling back gracefully to Google Maps web directions if no native maps client exists.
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
     * Implicit Intent 2: "Paylaş" (Mekan Paylaşımı)
     * Shares place name, category, rating, address, and Google Maps link via system chooser.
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
     * Implicit Intent 3: "Konumumu Paylaş" (Kullanıcının Canlı GPS Konumunu Paylaşması)
     * Shares the user's current GPS coordinates and Google Maps pin link with external apps.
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
