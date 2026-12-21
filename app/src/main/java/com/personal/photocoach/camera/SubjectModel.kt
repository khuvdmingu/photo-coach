package com.personal.photocoach.camera

import android.content.Context
import com.personal.photocoach.coach.Subject
import com.personal.photocoach.coach.SubjectDecoder
import com.personal.photocoach.coach.Upright
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/**
 * 사물 알아보기. 폰 안에서만 돌고 인터넷을 쓰지 않는다.
 * 모델: Google EfficientDet-Lite0 int8 (Apache-2.0), 실행: LiteRT. 한 스레드에서만 부른다.
 */
class SubjectModel(context: Context, private val known: Set<Int>) : AutoCloseable {
    private val size = SubjectDecoder.SIZE
    private val net: Interpreter
    private val input = ByteBuffer.allocateDirect(size * size * 3).order(ByteOrder.nativeOrder())
    private val scoreAt: Int
    private val cells = SubjectDecoder.anchors.size / 4
    private val scores = ByteBuffer.allocateDirect(cells * SubjectDecoder.KINDS * 4).order(ByteOrder.nativeOrder())
    private val boxes = ByteBuffer.allocateDirect(cells * 4 * 4).order(ByteOrder.nativeOrder())

    init {
        val file = context.assets.openFd("models/subjects.tflite").use { fd ->
            fd.createInputStream().channel.use { it.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength) }
        }
        net = Interpreter(file, Interpreter.Options().setNumThreads(2))
        scoreAt = if (net.getOutputTensor(0).shape().last() == SubjectDecoder.KINDS) 0 else 1
    }

    /** 긴 쪽이 320 이하인 바로 선 그림을 넣는다. 남는 자리는 회색 */
    fun find(img: Upright): List<Subject> {
        require(img.w <= size && img.h <= size)
        input.rewind()
        for (y in 0 until size) for (x in 0 until size) {
            val c = if (x < img.w && y < img.h) img.px[y * img.w + x] else 0x808080
            input.put((c shr 16).toByte())
            input.put((c shr 8).toByte())
            input.put(c.toByte())
        }
        input.rewind()
        scores.rewind()
        boxes.rewind()
        net.runForMultipleInputsOutputs(arrayOf<Any>(input), mapOf<Int, Any>(scoreAt to scores, 1 - scoreAt to boxes))
        scores.rewind()
        boxes.rewind()
        return SubjectDecoder.decode(scores.asFloatBuffer(), boxes.asFloatBuffer(), img.w, img.h, known)
    }

    override fun close() = net.close()
}
