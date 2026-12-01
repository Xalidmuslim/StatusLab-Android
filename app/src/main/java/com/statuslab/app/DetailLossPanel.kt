package com.statuslab.app

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlin.math.abs

@Composable
internal fun DetailLossPanel(before:Uri,after:Uri) {
    val context=LocalContext.current
    var open by remember(before,after) { mutableStateOf(false) }
    OutlinedButton(onClick={open=!open},modifier=Modifier.fillMaxWidth()) { Text(if(open) "Скрыть карту деталей" else "Карта потери деталей") }
    if(open) {
        val result by produceState<Pair<Bitmap?,String>>(null to "Анализ…",before,after) {
            value=withContext(Dispatchers.IO) {
                val a=thumb(context,before,false,720) ?: return@withContext null to "Оригинал недоступен"
                try {
                    val b=thumb(context,after,false,720) ?: return@withContext null to "Результат недоступен"
                    try {
                        if(abs((a.width.toDouble()/a.height)/(b.width.toDouble()/b.height)-1.0)>0.025)
                            return@withContext null to "Карта недоступна: пропорции различаются"
                        val w=a.width;val h=a.height
                        val scaled=Bitmap.createScaledBitmap(b,w,h,true)
                        try {
                            val x=IntArray(w*h);val y=IntArray(w*h)
                            a.getPixels(x,0,w,0,0,w,h);scaled.getPixels(y,0,w,0,0,w,h)
                            val losses=edgeLossMap(IntArray(x.size){lumaOf(x[it])},IntArray(y.size){lumaOf(y[it])},w,h)
                            for(i in x.indices) {
                                val l=lumaOf(x[i])/4
                                val heat=(losses[i]*3).coerceIn(0,255)
                                x[i]=Color.rgb(maxOf(l,heat),l*(255-heat)/255,l*(255-heat)/255)
                            }
                            Bitmap.createBitmap(x,w,h,Bitmap.Config.ARGB_8888) to ""
                        } finally { if(scaled!==b) scaled.recycle() }
                    } finally { b.recycle() }
                } finally { a.recycle() }
            }
        }
        result.first?.let { Image(it.asImageBitmap(),contentDescription="Карта ослабления контраста границ",modifier=Modifier.fillMaxWidth().height(220.dp),contentScale=ContentScale.Fit) }
        if(result.second.isNotEmpty()) Text(result.second,style=MaterialTheme.typography.bodySmall)
        Text("Красным — локальное ослабление границ после нормализации до 720 px. Сравнивайте одинаковую композицию. Это не OCR и не измерение всей детализации.",style=MaterialTheme.typography.bodySmall)
    }
}
