package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.PlaceCategory
import org.osmdroid.util.GeoPoint
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Coğrafi hesaplama (Haversine mesafe ölçümü), mesafe biçimlendirme ve
 * OSMDroid haritası için kategoriye özel özel vektör pin ikonları üreten yardımcı nesne.
 */
object GeoUtils {

    /** Konum izni verilmediğinde veya GPS alınamadığında kullanılan İzmir Konak/Alsancak merkez koordinatı. */
    const val IZMIR_DEFAULT_LAT = 38.4287
    const val IZMIR_DEFAULT_LNG = 27.1415

    /** Varsayılan İzmir merkezini OSMDroid GeoPoint nesnesi olarak döndürür. */
    fun defaultIzmirGeoPoint(): GeoPoint = GeoPoint(IZMIR_DEFAULT_LAT, IZMIR_DEFAULT_LNG)

    /**
     * Haversine formülü ile iki GPS koordinatı arasındaki kuş uçuşu mesafeyi kilometre cinsinden hesaplar.
     *
     * @param lat1 Birinci noktanın enlemi (derece).
     * @param lon1 Birinci noktanın boylamı (derece).
     * @param lat2 İkinci noktanın enlemi (derece).
     * @param lon2 İkinci noktanın boylamı (derece).
     * @return Kilometre cinsinden mesafe.
     */
    fun distanceInKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2.0)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    /**
     * Mesafeyi kullanıcı dostu Türkçe etikete dönüştürür:
     * 1 km altındaysa metre (örn. "450 m"), 1 km ve üzerindeyse kilometre (örn. "2.4 km") gösterir.
     */
    fun formatDistance(context: Context, distanceKm: Double): String {
        return if (distanceKm < 1.0) {
            val meters = (distanceKm * 1000).toInt().coerceAtLeast(10)
            context.getString(R.string.explore_distance_m, meters)
        } else {
            context.getString(R.string.explore_distance_km, distanceKm)
        }
    }

    /**
     * Her kategori (Kafe, Çalışma Alanı, Konser, Sergi, Park) için farklı renk kodlu ve
     * içinde özel vektör sembol (kahve fincanı, dizüstü, nota, tablo, ağaç) barındıran
     * damla şeklinde harita pin ikonu (Drawable) oluşturur.
     *
     * @param isSelected Pin kullanıcı tarafından seçiliyse daha büyük boyutta ve dış halka vurgusuyla çizilir.
     */
    fun createCategoryMarkerDrawable(
        context: Context,
        category: PlaceCategory,
        isSelected: Boolean = false
    ): Drawable {
        val density = context.resources.displayMetrics.density
        val baseSize = if (isSelected) 54f else 42f
        val widthPx = (baseSize * density).toInt()
        val heightPx = (baseSize * 1.24f * density).toInt()

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val pinColor = ContextCompat.getColor(context, category.colorRes)
        val cx = widthPx / 2f
        val radius = widthPx * 0.41f
        val circleCenterY = radius + (3f * density)

        // Seçili pinin etrafında yarı saydam vurgu halkası çizer.
        if (isSelected) {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pinColor
                alpha = 64
                style = Paint.Style.FILL
            }
            canvas.drawCircle(cx, circleCenterY, radius + 3f * density, haloPaint)
        }

        // Harita üzerinde derinlik hissi vermek için alt zemin gölgesi çizer.
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(60, 16, 28, 32)
            style = Paint.Style.FILL
        }
        canvas.drawOval(
            RectF(
                cx - radius * 0.48f,
                heightPx - 5f * density,
                cx + radius * 0.48f,
                heightPx - 1f * density
            ),
            shadowPaint
        )

        // Damla biçimli harita pin gövdesini oluşturur.
        val pinPath = Path().apply {
            addCircle(cx, circleCenterY, radius, Path.Direction.CW)
            moveTo(cx - radius * 0.72f, circleCenterY + radius * 0.52f)
            lineTo(cx, heightPx - 3f * density)
            lineTo(cx + radius * 0.72f, circleCenterY + radius * 0.52f)
            close()
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = pinColor
            style = Paint.Style.FILL
        }
        canvas.drawPath(pinPath, fillPaint)

        // Pin başlığını haritadan net ayırmak için beyaz dış çerçeve çizer.
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = (if (isSelected) 2.8f else 2.2f) * density
        }
        canvas.drawCircle(cx, circleCenterY, radius - strokePaint.strokeWidth / 2f, strokePaint)

        // Pin başlığının içine ilgili kategoriye özel beyaz vektör simgeyi çizer.
        drawCategoryIcon(canvas, category, cx, circleCenterY, radius * 0.54f, density)

        return BitmapDrawable(context.resources, bitmap)
    }

    /**
     * Seçilen kategoriye göre pin içine kahve fincanı, dizüstü bilgisayar, müzik notası,
     * sergi çerçevesi veya park ağacı simgelerini Canvas API ile vektörel olarak çizer.
     */
    private fun drawCategoryIcon(
        canvas: Canvas,
        category: PlaceCategory,
        cx: Float,
        cy: Float,
        size: Float,
        density: Float
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        when (category) {
            PlaceCategory.KAFE -> {
                // Kafe ikonu: fincan gövdesi, kulp, alt tabak ve buhar çizgileri
                val cupRect = RectF(cx - size * 0.62f, cy - size * 0.25f, cx + size * 0.35f, cy + size * 0.52f)
                canvas.drawRoundRect(cupRect, size * 0.2f, size * 0.2f, fillPaint)
                val handleRect = RectF(cx + size * 0.28f, cy - size * 0.12f, cx + size * 0.68f, cy + size * 0.30f)
                canvas.drawArc(handleRect, -90f, 180f, false, strokePaint)
                canvas.drawLine(cx - size * 0.70f, cy + size * 0.68f, cx + size * 0.55f, cy + size * 0.68f, strokePaint)
                canvas.drawLine(cx - size * 0.28f, cy - size * 0.42f, cx - size * 0.28f, cy - size * 0.66f, strokePaint)
                canvas.drawLine(cx + size * 0.04f, cy - size * 0.42f, cx + size * 0.04f, cy - size * 0.72f, strokePaint)
            }

            PlaceCategory.CALISMA_ALANI -> {
                // Çalışma alanı ikonu: dizüstü bilgisayar ekranı ve klavye tabanı
                val screenRect = RectF(cx - size * 0.65f, cy - size * 0.52f, cx + size * 0.65f, cy + size * 0.28f)
                canvas.drawRoundRect(screenRect, size * 0.14f, size * 0.14f, strokePaint)
                val innerRect = RectF(cx - size * 0.44f, cy - size * 0.32f, cx + size * 0.44f, cy + size * 0.08f)
                canvas.drawRect(innerRect, fillPaint)
                val basePath = Path().apply {
                    moveTo(cx - size * 0.85f, cy + size * 0.52f)
                    lineTo(cx + size * 0.85f, cy + size * 0.52f)
                    lineTo(cx + size * 0.72f, cy + size * 0.36f)
                    lineTo(cx - size * 0.72f, cy + size * 0.36f)
                    close()
                }
                canvas.drawPath(basePath, fillPaint)
            }

            PlaceCategory.KONSER -> {
                // Konser ikonu: çift sekizlik müzik notası
                val noteRadius = size * 0.24f
                canvas.drawCircle(cx - size * 0.34f, cy + size * 0.44f, noteRadius, fillPaint)
                canvas.drawCircle(cx + size * 0.36f, cy + size * 0.30f, noteRadius, fillPaint)
                val stemsPath = Path().apply {
                    moveTo(cx - size * 0.14f, cy + size * 0.40f)
                    lineTo(cx - size * 0.14f, cy - size * 0.46f)
                    lineTo(cx + size * 0.56f, cy - size * 0.62f)
                    lineTo(cx + size * 0.56f, cy + size * 0.26f)
                }
                canvas.drawPath(stemsPath, strokePaint)
                val beamPaint = Paint(strokePaint).apply { strokeWidth = 2.6f * density }
                canvas.drawLine(cx - size * 0.14f, cy - size * 0.44f, cx + size * 0.56f, cy - size * 0.60f, beamPaint)
            }

            PlaceCategory.SERGI -> {
                // Sergi ikonu: çerçeveli sanat tablosu (güneş ve dağ silueti)
                val frameRect = RectF(cx - size * 0.68f, cy - size * 0.58f, cx + size * 0.68f, cy + size * 0.58f)
                canvas.drawRoundRect(frameRect, size * 0.16f, size * 0.16f, strokePaint)
                canvas.drawCircle(cx - size * 0.26f, cy - size * 0.20f, size * 0.14f, fillPaint)
                val mountainPath = Path().apply {
                    moveTo(cx - size * 0.50f, cy + size * 0.40f)
                    lineTo(cx - size * 0.08f, cy - size * 0.04f)
                    lineTo(cx + size * 0.16f, cy + size * 0.20f)
                    lineTo(cx + size * 0.34f, cy + size * 0.02f)
                    lineTo(cx + size * 0.52f, cy + size * 0.40f)
                    close()
                }
                canvas.drawPath(mountainPath, fillPaint)
            }

            PlaceCategory.PARK -> {
                // Park ikonu: iki katmanlı ağaç tacı ve gövde
                val topCanopy = Path().apply {
                    moveTo(cx, cy - size * 0.76f)
                    lineTo(cx - size * 0.50f, cy - size * 0.08f)
                    lineTo(cx + size * 0.50f, cy - size * 0.08f)
                    close()
                }
                val bottomCanopy = Path().apply {
                    moveTo(cx, cy - size * 0.32f)
                    lineTo(cx - size * 0.66f, cy + size * 0.36f)
                    lineTo(cx + size * 0.66f, cy + size * 0.36f)
                    close()
                }
                canvas.drawPath(topCanopy, fillPaint)
                canvas.drawPath(bottomCanopy, fillPaint)
                val trunkRect = RectF(cx - size * 0.14f, cy + size * 0.34f, cx + size * 0.14f, cy + size * 0.72f)
                canvas.drawRect(trunkRect, fillPaint)
            }
        }
    }

    /**
     * Kullanıcının haritadaki güncel GPS konumunu göstermek için yarı saydam dış halkalı
     * belirgin mavi/petrol konum işaretçisi (Drawable) üretir.
     */
    fun createUserLocationMarkerDrawable(context: Context): Drawable {
        val density = context.resources.displayMetrics.density
        val sizePx = (28f * density).toInt()
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val c = sizePx / 2f

        // Dış şeffaf konum doğruluk halkası
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 14, 90, 109)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(c, c, c, haloPaint)

        // Beyaz kenar halkası
        val whiteRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(c, c, c * 0.62f, whiteRingPaint)

        // Merkez ana konum noktası
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.aegean_primary)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(c, c, c * 0.44f, dotPaint)

        return BitmapDrawable(context.resources, bitmap)
    }
}
