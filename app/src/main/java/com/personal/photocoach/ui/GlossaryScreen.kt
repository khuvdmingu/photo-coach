package com.personal.photocoach.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Term

/**
 * 용어 모음과 사진 실습. 읽기 여부는 점 색으로 구분한다.
 * 여기서는 카메라가 없어서 '직접 해 보기'는 빠진다.
 */
@Composable
fun GlossaryScreen(content: Content, learned: Set<String>, habit: Habits.Top?, onForget: () -> Unit, onLearn: (String) -> Unit, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Term?>(null) }
    var quiz by remember { mutableStateOf(false) }
    val seen = content.terms.count { it.id in learned }

    Box(Modifier.fillMaxSize().background(Ink.Bg)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LinkButton("뒤로", onClick = onBack)
            }
            Column(Modifier.padding(horizontal = 24.dp)) {
                Txt("용어 모음", Type.Display)
                VGap(4.dp)
                Txt(content.terms.size.toString() + "개 가운데 " + seen + "개를 봤어요", Type.Soft)
            }
            VGap(16.dp)
            LazyColumn(Modifier.fillMaxSize()) {
                if (habit != null) item {
                    HabitCard(habit, content.term(habit.tip.term), onForget) { open = it }
                    VGap(24.dp)
                }
                item {
                    PracticeShelf(content, openQuiz = { quiz = true }) { open = it }
                    VGap(20.dp)
                    Txt("전체 용어", Type.Section, Modifier.padding(horizontal = 24.dp))
                }
                items(content.terms, key = { it.id }) { t ->
                    val got = t.id in learned
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .press { open = t }
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                            .semantics { stateDescription = if (got) "읽음" else "새 용어" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (got) Ink.Good else Ink.Primary))
                        HGap(14.dp)
                        Column(Modifier.weight(1f)) {
                            Txt(t.title, Type.Title)
                            VGap(2.dp)
                            Txt(t.plain.ifBlank { t.oneLine }, Type.Soft, maxLines = 1)
                        }
                    }
                    Hairline(Modifier.padding(horizontal = 24.dp))
                }
                item { Spacer(Modifier.padding(24.dp)) }
            }
        }

        Sheet(visible = quiz, onDismiss = { quiz = false }) { CompositionQuiz(content) { quiz = false } }

        val shown = keepLast(open)
        Sheet(visible = open != null, onDismiss = { open = null }) {
            val t = shown
            if (t != null) {
                LaunchedEffect(t.id) { onLearn(t.id) }
                TermCard(term = t, controls = null, onClose = { open = null })
            }
        }
    }
}

/** 최근 사진에서 자주 떠 있던 안내 하나 */
@Composable
private fun HabitCard(h: Habits.Top, term: Term?, onForget: () -> Unit, onTerm: (Term) -> Unit) {
    val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
    Column(
        Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(shape).background(Ink.Card)
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    ) {
        Txt("요즘 자주 놓치는 것", Type.Label, color = Ink.TextSoft)
        VGap(8.dp)
        Txt(h.tip.text, Type.Body)
        VGap(4.dp)
        Txt("최근 찍은 " + h.shots + "장 가운데 " + h.count + "장에서 찍는 순간 이 안내가 떠 있었어요.", Type.Meta)
        VGap(4.dp)
        // 왼쪽 글자 줄에 맞게 버튼 안쪽 여백만큼 당긴다
        Row(Modifier.offset(x = (-12).dp)) {
            if (term != null) LinkButton(term.name + " 알아보기", color = Ink.Primary) { onTerm(term) }
            LinkButton("기록 지우기", color = Ink.TextSoft, onClick = onForget)
        }
    }
}
