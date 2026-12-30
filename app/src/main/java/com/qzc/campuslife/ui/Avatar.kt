package com.qzc.campuslife.ui

import android.content.Context
import android.graphics.*
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.qzc.campuslife.data.IcsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

internal const val AVATAR_KEY = "avatar_uri"
internal const val PROFILE_NAME_KEY = "profile_nickname"
internal const val PROFILE_NAME_LIMIT = 24
internal fun displayName(raw: String?): String = raw?.trim()?.takeIf { it.isNotEmpty() } ?: "同学"
internal fun nicknameInitial(name: String): String {
    val value = displayName(name)
    return String(Character.toChars(value.codePointAt(0)))
}
private fun avatarFile(ctx: Context, id: String?): File? =
    id?.takeIf { Regex("avatar-[0-9a-f-]+\\.jpg").matches(it) }?.let { File(ctx.filesDir,it) }

@Suppress("DEPRECATION")
internal fun saveAvatar(ctx: Context, uri: Uri) {
    val resolver = ctx.contentResolver
    val orientation = runCatching { resolver.openInputStream(uri)?.use {
        ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,1)
    } }.getOrNull() ?: 1
    val crop = requireNotNull(resolver.openInputStream(uri)).use { stream ->
        val decoder = requireNotNull(BitmapRegionDecoder.newInstance(stream,false))
        try {
            val side = minOf(decoder.width,decoder.height)
            require(side>0)
            val x=(decoder.width-side)/2
            val y=(decoder.height-side)/2
            val opt=BitmapFactory.Options()
            while(side / opt.inSampleSize.coerceAtLeast(1) > 768) opt.inSampleSize=opt.inSampleSize.coerceAtLeast(1)*2
            requireNotNull(decoder.decodeRegion(Rect(x,y,x+side,y+side),opt))
        } finally { decoder.recycle() }
    }
    val m=Matrix().apply {
        when(orientation) {
            2 -> setScale(-1f,1f)
            3 -> setRotate(180f)
            4 -> setScale(1f,-1f)
            5 -> { setRotate(90f); postScale(-1f,1f) }
            6 -> setRotate(90f)
            7 -> { setRotate(-90f); postScale(-1f,1f) }
            8 -> setRotate(-90f)
        }
    }
    val rotated=Bitmap.createBitmap(crop,0,0,crop.width,crop.height,m,true)
    val side=minOf(384,rotated.width)
    val thumb=Bitmap.createScaledBitmap(rotated,side,side,true)
    val file=File.createTempFile("avatar-",".jpg",ctx.filesDir)
    try {
        file.outputStream().use { check(thumb.compress(Bitmap.CompressFormat.JPEG,88,it)) }
        synchronized(AVATAR_KEY) {
            val prefs=IcsStore.prefs(ctx)
            val old=avatarFile(ctx,prefs.getString(AVATAR_KEY,null))
            check(prefs.edit().putString(AVATAR_KEY,file.name).commit())
            old?.delete()
        }
    } catch(e: Exception) {
        file.delete()
        throw e
    } finally {
        if (thumb !== rotated) thumb.recycle()
        if (rotated !== crop) rotated.recycle()
        crop.recycle()
    }
}

internal fun clearAvatar(ctx: Context) = synchronized(AVATAR_KEY) {
    val prefs=IcsStore.prefs(ctx)
    val file=avatarFile(ctx,prefs.getString(AVATAR_KEY,null))
    check(prefs.edit().remove(AVATAR_KEY).commit())
    file?.let { check(!it.exists() || it.delete()) }
    Unit
}

@Composable
internal fun Avatar(id: String?, modifier: Modifier = Modifier, name: String = "同学") {
    val ctx=LocalContext.current
    val bitmap by produceState<Bitmap?>(null,id) {
        value=withContext(Dispatchers.IO) { avatarFile(ctx,id)?.let {
            BitmapFactory.decodeFile(it.path,BitmapFactory.Options().apply { inSampleSize=2 })
        } }
    }
    val colors=MaterialTheme.colorScheme
    Box(modifier.clip(CircleShape).background(colors.primaryContainer),contentAlignment=Alignment.Center) {
        Crossfade(bitmap,animationSpec=tween(MotionTiming.duration(160)),label="avatar") { pic ->
            Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
                if(pic==null) Text(nicknameInitial(name),color=colors.onPrimaryContainer,style=MaterialTheme.typography.titleLarge)
                else Image(pic.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            }
        }
    }
}

