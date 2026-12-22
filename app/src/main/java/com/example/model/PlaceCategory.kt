package com.example.model

import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R

enum class PlaceCategory(
    @get:StringRes val labelRes: Int,
    @get:ColorRes val colorRes: Int,
    @get:DrawableRes val defaultImageRes: Int,
    val badgeSymbol: String
) {
    KAFE(
        labelRes = R.string.category_kafe,
        colorRes = R.color.cat_kafe,
        defaultImageRes = R.drawable.img_izmir_cafe_1797860606832,
        badgeSymbol = "☕"
    ),
    CALISMA_ALANI(
        labelRes = R.string.category_calisma,
        colorRes = R.color.cat_calisma,
        defaultImageRes = R.drawable.img_izmir_cowork_1797860609281,
        badgeSymbol = "💻"
    ),
    KONSER(
        labelRes = R.string.category_konser,
        colorRes = R.color.cat_konser,
        defaultImageRes = R.drawable.img_izmir_culture_1797860608985,
        badgeSymbol = "🎵"
    ),
    SERGI(
        labelRes = R.string.category_sergi,
        colorRes = R.color.cat_sergi,
        defaultImageRes = R.drawable.img_izmir_culture_1797860608985,
        badgeSymbol = "🎨"
    ),
    PARK(
        labelRes = R.string.category_park,
        colorRes = R.color.cat_park,
        defaultImageRes = R.drawable.img_izmir_park_1797860609790,
        badgeSymbol = "🌴"
    )
}
