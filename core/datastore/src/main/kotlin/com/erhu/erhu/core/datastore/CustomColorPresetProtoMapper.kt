package com.erhu.erhu.core.datastore

import com.erhu.erhu.core.datastore.proto.CustomColorPresetProto
import com.erhu.erhu.core.model.CustomColorPreset

fun CustomColorPresetProto.toDomain(): CustomColorPreset =
    CustomColorPreset(
        id = id,
        name = name,
        appBgColor = appBgColor.takeIf { it != 0 },
        pillColor = pillColor.takeIf { it != 0 },
        iconColor = iconColor.takeIf { it != 0 },
        primaryFontColor = primaryFontColor.takeIf { it != 0 },
        secondaryFontColor = secondaryFontColor.takeIf { it != 0 },
        nowPlayingCardColor = nowPlayingCardColor.takeIf { it != 0 },
        lyricsCardColor = lyricsCardColor.takeIf { it != 0 },
        nowPlayingBgColor = nowPlayingBgColor.takeIf { it != 0 },
        overrideAppBgEnabled = overrideAppBgEnabled,
        overrideNowPlayingBgEnabled = overrideNowPlayingBgEnabled,
    )

fun CustomColorPreset.toProto(): CustomColorPresetProto =
    CustomColorPresetProto
        .newBuilder()
        .setId(id)
        .setName(name)
        .setAppBgColor(appBgColor ?: 0)
        .setPillColor(pillColor ?: 0)
        .setIconColor(iconColor ?: 0)
        .setPrimaryFontColor(primaryFontColor ?: 0)
        .setSecondaryFontColor(secondaryFontColor ?: 0)
        .setNowPlayingCardColor(nowPlayingCardColor ?: 0)
        .setLyricsCardColor(lyricsCardColor ?: 0)
        .setNowPlayingBgColor(nowPlayingBgColor ?: 0)
        .setOverrideAppBgEnabled(overrideAppBgEnabled)
        .setOverrideNowPlayingBgEnabled(overrideNowPlayingBgEnabled)
        .build()
