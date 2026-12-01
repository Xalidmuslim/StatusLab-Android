package com.statuslab.app

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LocalStudioPalette=staticCompositionLocalOf { studioPalette(false) }
internal val LocalStudioHaptics=staticCompositionLocalOf { true }

@Composable
internal fun StudioTheme(dark:Boolean,haptics:Boolean,content:@Composable ()->Unit) {
    val p=studioPalette(dark)
    val base=if(dark) darkColorScheme() else lightColorScheme()
    val colors=base.copy(primary=Color(p.primary),onPrimary=Color(p.onPrimary),
        primaryContainer=Color(p.soft),onPrimaryContainer=Color(p.ink),
        secondary=Color(p.primary),onSecondary=Color(p.onPrimary),secondaryContainer=Color(p.soft),onSecondaryContainer=Color(p.ink),
        background=Color(p.background),onBackground=Color(p.ink),surface=Color(p.surface),onSurface=Color(p.ink),
        surfaceVariant=Color(p.soft),onSurfaceVariant=Color(p.muted),outline=Color(p.muted),outlineVariant=Color(p.border),
        surfaceContainer=Color(p.surface),surfaceContainerLow=Color(p.surface),surfaceContainerHigh=Color(p.soft),
        surfaceTint=Color(p.primary))
    val default=Typography()
    val typography=default.copy(
        headlineLarge=default.headlineLarge.copy(fontSize=32.sp,fontWeight=FontWeight.Bold,letterSpacing=(-0.7).sp),
        headlineMedium=default.headlineMedium.copy(fontWeight=FontWeight.Bold,letterSpacing=(-0.5).sp),
        headlineSmall=default.headlineSmall.copy(fontWeight=FontWeight.SemiBold,letterSpacing=(-0.3).sp),
        titleLarge=default.titleLarge.copy(fontWeight=FontWeight.SemiBold),
        titleMedium=default.titleMedium.copy(fontWeight=FontWeight.SemiBold),
        labelLarge=default.labelLarge.copy(fontWeight=FontWeight.SemiBold))
    CompositionLocalProvider(LocalStudioPalette provides p,LocalStudioHaptics provides haptics) {
        MaterialTheme(colorScheme=colors,typography=typography,shapes=Shapes(
            extraSmall=RoundedCornerShape(8.dp),small=RoundedCornerShape(12.dp),
            medium=RoundedCornerShape(16.dp),large=RoundedCornerShape(20.dp),extraLarge=RoundedCornerShape(24.dp)),content=content)
    }
}
@Composable
internal fun studioTick():()->Unit {
    val haptic=LocalHapticFeedback.current
    val enabled=LocalStudioHaptics.current
    return { if(enabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}
@Composable
internal fun StudioIcon(@DrawableRes id:Int,modifier:Modifier=Modifier.size(24.dp),tint:Color=MaterialTheme.colorScheme.primary,description:String?=null) {
    Icon(painterResource(id),contentDescription=description,modifier=modifier,tint=tint)
}
