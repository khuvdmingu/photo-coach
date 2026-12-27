package com.personal.photocoach.camera

import android.content.Context
import com.personal.photocoach.color.Grade
import com.personal.photocoach.data.Look
import org.json.JSONObject
import java.io.File

/**
 * 찍은 사진에 색을 입히는 일 하나. 맡길 때 파일로 적어 두고 끝나면 지운다.
 * 찍자마자 최근 앱에서 밀어 닫으면 기다리던 일이 사라져, 고른 색이 빠진 사진만 남기 때문이다.
 */
class ColorJob(
    val uri: String, val params: LookParams, val cinema: Float?, val keepOriginal: Boolean,
    val label: String, val name: String, val screenTurn: Int, val stamp: Boolean,
) {
    fun json(): JSONObject = JSONObject().put("uri", uri).put("look", params.look?.id ?: "")
        .put("amount", params.amount.toDouble()).put("warmth", params.warmth.toDouble()).put("texture", params.texture.toDouble())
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
                o.getString("uri"), LookParams(worn, num("amount"), num("warmth"), num("texture"), Grade.parse(o.getJSONObject("grade"))),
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

    fun left(context: Context): List<File> = dir(context).listFiles().orEmpty().sortedBy { it.name }
}
