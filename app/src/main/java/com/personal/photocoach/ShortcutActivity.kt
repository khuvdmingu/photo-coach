package com.personal.photocoach

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * 앱 아이콘을 길게 눌러 고르는 바로 가기가 먼저 닿는 곳. 아무것도 보이지 않고 바로 [MainActivity] 로 넘긴다.
 * 안드로이드는 바로 가기로 열 때 그 활동의 묶음을 통째로 닫고 새로 연다. 곧장 MainActivity 를 가리키면 만들던 영상과 받던 사진을 잃는다.
 */
class ShortcutActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("open", intent.getStringExtra("open")),
        )
        finish()
    }
}
