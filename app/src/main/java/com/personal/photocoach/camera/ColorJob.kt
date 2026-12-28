package com.personal.photocoach.camera

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.personal.photocoach.color.Grade
import com.personal.photocoach.data.Look
import org.json.JSONObject
import java.io.File

/**
 * 찍은 사진에 색을 입히는 일 하나. 찍을 때 파일로 적어 두고 끝나면 지운다.
 * 찍자마자 최근 앱에서 밀어 닫으면 기다리던 일이 사라져, 고른 색이 빠진 사진만 남기 때문이다.
 * 사진을 받은 다음에 적으면 갤러리에 들어온 때와 앱이 그것을 아는 때 사이에 꺼질 때를 놓친다. 그래서 주소가 아니라 [name] 으로 찾는다.
 */
class ColorJob(
    val params: LookParams, val cinema: Float?, val keepOriginal: Boolean,
    val label: String, val name: String, val screenTurn: Int, val stamp: Boolean,
) {
    fun json(): JSONObject = JSONObject().put("look", params.look?.id ?: "")
        .put("amount", params.amount.toDouble()).put("warmth", params.warmth.toDouble()).put("texture", params.texture.toDouble())
        .put("skin", params.skin)
        .put("grade", params.grade.json()).put("keep", keepOriginal).put("label", label).put("name", name)
        .put("turn", screenTurn).put("stamp", stamp)
        .also { o -> cinema?.let { o.put("cinema", it.toDouble()) } }

    companion object {
        /** 못 읽거나 그 색감이 앱에서 빠졌으면 null */
        fun parse(text: String, look: (String) -> Look?): ColorJob? = runCatching {
            val o = JSONObject(text)
            val id = o.getString("look")
            val worn = if (id.isEmpty()) null else look(id) ?: return null
            fun num(key: String) = o.getDouble(key).toFloat()
            ColorJob(
                LookParams(worn, num("amount"), num("warmth"), num("texture"), Grade.parse(o.getJSONObject("grade")), o.optBoolean("skin")),
                if (o.has("cinema")) num("cinema") else null, o.getBoolean("keep"), o.getString("label"), o.getString("name"),
                o.getInt("turn"), o.getBoolean("stamp"),
            )
        }.getOrNull()
    }
}

/** 적어 둔 [ColorJob] 들이 있는 폴더 */
object ColorJobs {
    private fun dir(context: Context) = File(context.filesDir, "color_jobs")

    /** 자리가 없어 못 적어도 색은 그대로 입힌다 */
    fun add(context: Context, job: ColorJob): File? = runCatching {
        File(dir(context).apply { mkdirs() }, job.name + ".json").apply { writeText(job.json().toString()) }
    }.getOrNull()

    /** 그 일을 할 사진. 받기 전에 꺼졌거나 이미 색을 입히고 원본을 지웠으면 없다 */
    fun photo(context: Context, job: ColorJob): Uri? {
        val all = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        return context.contentResolver.query(
            all, arrayOf(MediaStore.MediaColumns._ID),
            MediaStore.MediaColumns.DISPLAY_NAME + " = ? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " = ?",
            arrayOf(job.name + ".jpg", "Pictures/PhotoCoach/"), null,
        )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(all, it.getLong(0)) else null }
    }

    fun left(context: Context): List<File> = dir(context).listFiles().orEmpty().sortedBy { it.name }
}
