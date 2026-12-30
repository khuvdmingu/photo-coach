package com.personal.photocoach.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.personal.photocoach.coach.Habits
import com.personal.photocoach.data.Content
import com.personal.photocoach.data.Term
import com.personal.photocoach.data.TryNow
import com.personal.photocoach.data.findTerms
import com.personal.photocoach.data.tryNow
import java.time.LocalDateTime
import kotlinx.coroutines.launch

/**
 * 용어 모음과 사진 실습. 읽기 여부는 점 색으로 구분한다.
 * 여기서는 카메라가 없어서 '직접 해 보기'는 빠진다.
 */
@Composable
fun GlossaryScreen(content: Content, learned: Set<String>, practiced: Set<String>, onPractice: (String) -> Unit, habit: Habits.Top?, onForget: () -> Unit, onLearn: (String) -> Unit, onGo: (Term) -> Unit, onBack: () -> Unit) {
    var open by remember { mutableStateOf<Term?>(null) }
    var quiz by remember { mutableStateOf(false) }
    val seen = content.terms.count { it.id in learned }
    var query by rememberSaveable { mutableStateOf("") }
    // 빈칸은 모두, UNSEEN 은 아직 안 본 것, 나머지는 terms.json 의 갈래
    var kind by rememberSaveable { mutableStateOf("") }
    val finding = query.isNotBlank()
    // 안 본 것은 고른 순간의 것으로 둔다. 카드를 열자마자 읽은 줄이 사라지면 헷갈린다
    val fresh = remember(kind) { learned }
    val shownTerms = remember(query, kind, content) {
        if (finding) findTerms(content.terms, query)
        else content.terms.filter { kind.isEmpty() || if (kind == UNSEEN) it.id !in fresh else it.kind == kind }
    }
    // 때에 맞춰 하나만 권한다. 낮에 열어 두었다가 밤에 돌아와도 맞게
    var hour by remember { mutableIntStateOf(LocalDateTime.now().hour) }
    LifecycleResumeEffect(Unit) {
        hour = LocalDateTime.now().hour
        onPauseOrDispose { }
    }
    val now = remember(practiced, content, hour) {
        tryNow(content, practiced.mapNotNullTo(HashSet()) { if (it.startsWith(SHOT)) it.removePrefix(SHOT) else null }, LocalDateTime.now())
    }
    val focus = LocalFocusManager.current
    val show = { t: Term -> focus.clearFocus(); open = t }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 갈래를 고르면 목록을 위로 올린다. 그대로 두면 걸러진 것이 화면 아래에 가려 바뀐 줄 모른다
    val choose = { id: String ->
        focus.clearFocus()
        kind = id
        scope.launch { list.animateScrollToItem((if (habit != null) 1 else 0) + (if (now != null) 1 else 0) + PRACTICE_ROWS) }
        Unit
    }
    // 이름이 맞는 것이 맨 위에 온다. 내려 둔 채로 찾으면 그것이 가려진다
    LaunchedEffect(query) { if (finding) list.scrollToItem(0) }
    BackHandler(query.isNotEmpty()) { query = "" }

    Box(Modifier.fillMaxSize().background(Ink.Bg)) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            BackRow("뒤로", onBack)
            Column(Modifier.padding(horizontal = 24.dp)) {
                Txt("용어 모음", Type.Display)
                VGap(4.dp)
                Txt(content.terms.size.toString() + "개 가운데 " + seen + "개를 봤어요", Type.Soft)
                VGap(16.dp)
                TextBox(query, { query = it.take(20) }, "용어 찾기", "용어나 궁금한 것 찾기", icon = Ic.Search)
            }
            VGap(16.dp)
            LazyColumn(Modifier.fillMaxSize(), state = list) {
                if (finding) {
                    if (shownTerms.isEmpty()) item {
                        Txt("맞는 용어가 없어요. 흐림, 밝기처럼 짧은 말로 찾아보세요.", Type.Soft, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                    }
                } else {
                    if (habit != null) item {
                        HabitCard(habit, content.term(habit.tip.term), onForget, show)
                        VGap(24.dp)
                    }
                    if (now != null) item {
                        TryNowCard(now) { show(now.term) }
                        VGap(24.dp)
                    }
                    practiceShelf(content, practiced, openQuiz = { focus.clearFocus(); quiz = true }, open = show)
                    item {
                        VGap(24.dp)
                        Txt("전체 용어", Type.Section, Modifier.padding(horizontal = 24.dp))
                        VGap(12.dp)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Chip("모두", kind.isEmpty()) { choose("") }
                            if (seen < content.terms.size || kind == UNSEEN) Chip("안 본 것", kind == UNSEEN) { choose(UNSEEN) }
                            for ((id, name) in content.kinds) Chip(name, kind == id, Modifier.keepInView(kind == id)) { choose(id) }
                        }
                        VGap(4.dp)
                    }
                }
                items(shownTerms, key = { it.id }) { t ->
                    val got = t.id in learned
                    Column(Modifier.animateItem()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .press { show(t) }
                            .padding(horizontal = 24.dp, vertical = 12.dp)
                            .semantics { stateDescription = if (got) "읽음" else "새 용어" },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(if (got) Ink.Good else Ink.Primary))
                        HGap(12.dp)
                        Column(Modifier.weight(1f)) {
                            Txt(t.title, Type.Title)
                            VGap(2.dp)
                            Txt(t.plain.ifBlank { t.oneLine }, Type.Soft, maxLines = 1)
                        }
                    }
                    Hairline(Modifier.padding(horizontal = 24.dp))
                    }
                }
                item { Spacer(Modifier.padding(24.dp)) }
            }
        }

        Sheet(visible = quiz, name = "구도 찾기", onDismiss = { quiz = false }) { CompositionQuiz(content, onDone = { onPractice(QUIZ) }) { quiz = false } }

        val shown = keepLast(open)
        Sheet(visible = open != null, name = shown?.title ?: "용어", onDismiss = { open = null }, page = shown?.id) {
            val t = shown
            if (t != null) {
                LaunchedEffect(t.id) { onLearn(t.id) }
                TermCard(term = t, controls = null, beside = content.beside(t), onOther = { open = it }, onPractice = { onPractice(t.id) }, onGo = { onGo(t) }, onClose = { open = null })
            }
        }
    }
}

/** 갈래 고르기에서 아직 안 본 용어 */
private const val UNSEEN = "unseen"

/** 때에 맞는 연습 하나. 누르면 그 용어 카드가 열린다 */
@Composable
private fun TryNowCard(now: TryNow, onOpen: () -> Unit) {
    val shape = remember { SquircleShape(Radii.Card, Radii.SMOOTHING) }
    Row(
        Modifier.padding(horizontal = 24.dp).fillMaxWidth().press(onOpen).clip(shape).background(Ink.Card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PracticeSample(now.term.id, Modifier.size(80.dp))
        HGap(16.dp)
        Column(Modifier.weight(1f)) {
            Txt(now.say, Type.Meta)
            VGap(4.dp)
            Txt(now.term.name, Type.Label)
            VGap(4.dp)
            Txt(now.term.go, Type.Soft)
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
        // 지우면 되돌릴 수 없어서 그 자리에서 한 번 더 묻는다
        var sure by remember { mutableStateOf(false) }
        if (sure) Txt("지난 사진의 기록을 모두 지울까요? 되돌릴 수 없어요.", Type.Soft, color = Ink.Text)
        // 왼쪽 글자 줄에 맞게 버튼 안쪽 여백만큼 당긴다
        Row(Modifier.offset(x = (-12).dp)) {
            if (sure) {
                LinkButton("취소") { sure = false }
                LinkButton("모두 지우기", color = Ink.Danger, onClick = onForget)
            } else {
                if (term != null) LinkButton(term.name + " 알아보기", color = Ink.Primary) { onTerm(term) }
                LinkButton("기록 지우기", color = Ink.TextSoft) { sure = true }
            }
        }
    }
}
