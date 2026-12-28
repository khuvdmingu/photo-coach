package com.personal.photocoach

import com.personal.photocoach.ui.keepLastWords
import org.junit.Assert.assertEquals
import org.junit.Test

class LineEndTest {
    @Test fun keepsShortLastWordWithTheOneBefore() {
        assertEquals("아래 막대를 움직여서 기울어진 바다를 똑바로 맞춰\u00A0보세요.", keepLastWords("아래 막대를 움직여서 기울어진 바다를 똑바로 맞춰 보세요."))
        assertEquals("새 사진으로 저장했어요. 원본도 그대로\u00A0있어요.", keepLastWords("새 사진으로 저장했어요. 원본도 그대로 있어요."))
    }

    @Test fun keepsThreeWhenTheLastTwoAreTiny() {
        assertEquals("앞쪽 물건에 0.6배로 가까이\u00A0가\u00A0봐요.", keepLastWords("앞쪽 물건에 0.6배로 가까이 가 봐요."))
    }

    @Test fun leavesShortAndLongEndings() {
        for (s in listOf("", "맞춰 보세요.", "카메라에서 해 보기", "이 폰에서는 야간 처리를 쓸 수 없어서 기본처리로찍어요")) assertEquals(s, keepLastWords(s))
    }

    @Test fun worksOnEachParagraph() {
        assertEquals("한 줄이에요\n폰을 살짝 돌려 가운데 선과 맞춰\u00A0보세요.", keepLastWords("한 줄이에요\n폰을 살짝 돌려 가운데 선과 맞춰 보세요."))
    }
}
