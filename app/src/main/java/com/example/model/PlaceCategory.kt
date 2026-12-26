package com.example.model

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

/**
 * Şehir rehberindeki mekan ve etkinlik kategorilerini tanımlayan enum sınıfı.
 * Her kategori; Türkçe etiket kaynağına, harita/rozet rengine ve varsayılan kapak görseline sahiptir.
 */
enum class PlaceCategory(
    @get:StringRes val labelRes: Int,
    @get:ColorRes val colorRes: Int,
    @get:DrawableRes val defaultImageRes: Int,
    val badgeSymbol: String
) {
    /** Üçüncü nesil kahveciler ve geleneksel kahve durakları. */
    KAFE(
        labelRes = R.string.category_kafe,
        colorRes = R.color.cat_kafe,
        defaultImageRes = R.drawable.img_izmir_cafe_1797860606832,
        badgeSymbol = "☕"
    ),

    /** Ortak çalışma ofisleri (coworking) ve sessiz ders/proje alanları. */
    CALISMA_ALANI(
        labelRes = R.string.category_calisma,
        colorRes = R.color.cat_calisma,
        defaultImageRes = R.drawable.img_izmir_cowork_1797860609281,
        badgeSymbol = "💻"
    ),

    /** Açık hava sahneleri, sanat merkezleri ve canlı müzik mekanları. */
    KONSER(
        labelRes = R.string.category_konser,
        colorRes = R.color.cat_konser,
        defaultImageRes = R.drawable.img_izmir_culture_1797860608985,
        badgeSymbol = "🎵"
    ),

    /** Sanat galerileri, müzeler ve kültür merkezleri. */
    SERGI(
        labelRes = R.string.category_sergi,
        colorRes = R.color.cat_sergi,
        defaultImageRes = R.drawable.img_izmir_culture_1797860608985,
        badgeSymbol = "🎨"
    ),

    /** Sahil şeritleri, kent parkları ve açık hava dinlenme alanları. */
    PARK(
        labelRes = R.string.category_park,
        colorRes = R.color.cat_park,
        defaultImageRes = R.drawable.img_izmir_park_1797860609790,
        badgeSymbol = "🌴"
    )
}
