package com.team404.passlog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.content.res.Configuration
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private val teal = Color.rgb(8, 156, 145)
    private val ink = Color.rgb(31, 45, 56)
    private val muted = Color.rgb(107, 120, 130)
    private val pageBackground = Color.rgb(245, 247, 248)
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private var repository: PassLogRepository? = null
    private var auth: FirebaseAuth? = null
    private var currentStudy: Study? = null
    private var currentWeek: StudyWeek? = null
    private var page = "main"
    private var viewToken = 0

    override fun attachBaseContext(newBase: Context) {
        val korean = Locale.KOREAN
        Locale.setDefault(korean)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(korean)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = pageBackground
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
        }
        setContentView(root)
        if (FirebaseApp.initializeApp(this) == null) {
            screen("PassLog", false)
            label("Firebase 연결이 필요해요", 21, true)
            label("Firebase에서 Android 앱 com.team404.passlog를 등록한 뒤 app/google-services.json을 넣어주세요.", 15)
            label("설정 방법은 프로젝트의 README.md에 적어두었습니다.", 14)
            return
        }
        auth = FirebaseAuth.getInstance()
        repository = PassLogRepository(FirebaseFirestore.getInstance(), auth!!)
        if (auth!!.currentUser == null) login() else appMain()
    }

    private fun dp(value: Int) = (resources.displayMetrics.density * value).toInt()
    private fun cardBackground(color: Int = Color.WHITE) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(18).toFloat()
    }
    private fun text(value: String, size: Int = 15, bold: Boolean = false, color: Int = ink) =
        TextView(this).apply {
            this.text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
    private fun label(value: String, size: Int = 15, bold: Boolean = false, color: Int = ink) {
        val view = text(value, size, bold, color)
        view.setPadding(0, dp(7), 0, dp(7))
        body.addView(view)
    }
    private fun button(value: String, onClick: () -> Unit): Button {
        val b = Button(this).apply {
            text = value
            textSize = 15f
            isAllCaps = false
            setTextColor(Color.WHITE)
            background = cardBackground(teal)
            setOnClickListener { onClick() }
        }
        body.addView(b, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        return b
    }
    private fun simpleLink(value: String, onClick: () -> Unit) {
        val v = text(value, 14, true, teal)
        v.setPadding(0, dp(14), 0, dp(14))
        v.setOnClickListener { onClick() }
        body.addView(v)
    }
    private fun card(title: String, detail: String = "", onClick: (() -> Unit)? = null) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = cardBackground()
        }
        box.addView(text(title, 16, true))
        if (detail.isNotBlank()) box.addView(text(detail, 13, false, muted).apply {
            setPadding(0, dp(7), 0, 0)
        })
        if (onClick != null) box.setOnClickListener { onClick() }
        body.addView(box, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }
    private fun input(hint: String, value: String = "", type: Int = InputType.TYPE_CLASS_TEXT): EditText {
        val view = EditText(this).apply {
            setText(value)
            this.hint = hint
            inputType = type
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = cardBackground()
        }
        body.addView(view, LinearLayout.LayoutParams(-1, dp(49)).apply { bottomMargin = dp(10) })
        return view
    }
    private fun passwordInput(): EditText {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardBackground()
        }
        val field = EditText(this).apply {
            hint = "비밀번호"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            textSize = 15f
            background = null
            setPadding(dp(12), dp(12), dp(4), dp(12))
            setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
        }
        row.addView(field, LinearLayout.LayoutParams(0, -1, 1f))
        val toggle = text("보기", 14, true, teal).apply {
            contentDescription = "비밀번호 보기"
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(14), 0)
            setOnClickListener {
                val showing = field.transformationMethod is PasswordTransformationMethod
                field.transformationMethod = if (showing) null else PasswordTransformationMethod.getInstance()
                this.text = if (showing) "숨기기" else "보기"
                contentDescription = if (showing) "비밀번호 숨기기" else "비밀번호 보기"
                field.setSelection(field.text.length)
            }
        }
        row.addView(toggle, LinearLayout.LayoutParams(-2, -1))
        body.addView(row, LinearLayout.LayoutParams(-1, dp(49)).apply { bottomMargin = dp(10) })
        return field
    }
    private fun screen(title: String, back: Boolean = true): Int {
        val token = ++viewToken
        root.removeAllViews()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(12))
        }
        if (back) header.addView(text("‹", 32, false, teal).apply {
            setPadding(0, 0, dp(18), 0)
            setOnClickListener { goBack() }
        })
        header.addView(text(title, 23, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (page == "main") header.addView(text("알림", 14, true, teal).apply {
            setPadding(dp(8), dp(8), 0, dp(8))
            setOnClickListener { toast("새 알림이 있으면 이곳에서 확인할 수 있어요.") }
        })
        root.addView(header)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(28))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        if (page in listOf("main", "study", "weeks", "week", "tasks", "meetings", "materials")) addBottomNav()
        return token
    }

    private fun addBottomNav() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setBackgroundColor(Color.WHITE)
        }
        val selectedTab = when (page) {
            "main" -> 0
            "study", "weeks", "week", "tasks" -> 1
            "meetings" -> 2
            else -> 3
        }
        val items = listOf("⌂" to "홈", "◫" to "스터디", "▦" to "일정", "▤" to "자료")
        items.forEachIndexed { index, (icon, label) ->
            val tab = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(4), dp(3), dp(4))
                addView(text(icon, 22, false, if (selectedTab == index) teal else muted))
                addView(text(label, 11, selectedTab == index, if (selectedTab == index) teal else muted))
                setOnClickListener {
                    when (index) {
                        0 -> appMain()
                        1 -> if (currentStudy == null) appMain() else studyHome()
                        2 -> if (currentStudy == null) toast("먼저 스터디를 선택해주세요.") else showMeetings()
                        3 -> if (currentStudy == null) toast("먼저 스터디를 선택해주세요.") else showMaterials()
                    }
                }
            }
            bar.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(bar)
    }

    private fun section(title: String, action: String? = null, click: (() -> Unit)? = null) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(15), 0, dp(10))
        }
        row.addView(text(title, 19, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (action != null) row.addView(text(action, 13, true, teal).apply { setOnClickListener { click?.invoke() } })
        body.addView(row)
    }

    private fun summaryCard(title: String, detail: String, eyebrow: String = "", click: (() -> Unit)? = null): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(15), dp(17), dp(15))
            background = cardBackground()
        }
        if (eyebrow.isNotBlank()) box.addView(text(eyebrow, 12, true, teal).apply { setPadding(0, 0, 0, dp(5)) })
        box.addView(text(title, 16, true))
        box.addView(text(detail, 13, false, muted).apply { setPadding(0, dp(5), 0, 0) })
        if (click != null) box.setOnClickListener { click() }
        box.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) }
        return box
    }

    private fun pending(token: Int) = token == viewToken
    private fun error(reason: Throwable) {
        val raw = reason.localizedMessage.orEmpty()
        val message = when {
            raw.contains("permission", true) -> "이 스터디에 접근할 권한이 없어요. 참여 상태를 확인해주세요."
            raw.contains("network", true) || raw.contains("unavailable", true) -> "인터넷 연결을 확인한 뒤 다시 시도해주세요."
            raw.contains("password", true) || raw.contains("credential", true) -> "이메일 또는 비밀번호를 확인해주세요."
            raw.contains("email", true) -> "이메일 주소를 확인해주세요."
            raw.contains("already", true) -> "이미 등록된 계정이거나 스터디예요."
            reason is IllegalArgumentException || reason is IllegalStateException -> raw.ifBlank { "입력 내용을 확인해주세요." }
            else -> "처리하지 못했어요. 잠시 후 다시 시도해주세요."
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
    private fun loginError(reason: Throwable) {
        val code = (reason as? FirebaseAuthException)?.errorCode.orEmpty()
        val message = when (code) {
            "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_PASSWORD" -> "등록된 비밀번호와 일치하지 않아요. 다시 확인하거나 재설정해 주세요."
            "ERROR_USER_NOT_FOUND" -> "등록된 계정을 찾지 못했어요. 이메일을 확인하거나 회원가입해 주세요."
            "ERROR_TOO_MANY_REQUESTS" -> "로그인 시도가 많아 잠시 제한됐어요. 잠시 뒤 다시 시도해 주세요."
            "ERROR_NETWORK_REQUEST_FAILED" -> "인터넷 연결을 확인한 뒤 다시 시도해 주세요."
            else -> "로그인하지 못했어요. 이메일과 비밀번호를 확인해 주세요."
        }
        AlertDialog.Builder(this).setTitle("로그인 실패").setMessage(message)
            .setPositiveButton("확인", null).show()
    }
    private fun repo() = checkNotNull(repository)
    private fun selected() = checkNotNull(currentStudy)
    private fun owner() = currentStudy?.ownerId == repo().uid
    private fun date(ms: Long) = if (ms <= 0) "날짜 미정" else SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(Date(ms))
    private fun parseDate(text: String): Long? = try {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).apply { isLenient = false }.parse(text)?.time
    } catch (_: Exception) { null }
    private fun defaultDate() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(System.currentTimeMillis() + 86_400_000))

    private fun login() {
        page = "login"
        screen("", false)
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(58), 0, dp(12))
        }
        val mark = text("P", 22, true, Color.WHITE).apply {
            gravity = Gravity.CENTER
            background = cardBackground(teal)
        }
        brand.addView(mark, LinearLayout.LayoutParams(dp(44), dp(44)))
        brand.addView(text("PassLog", 28, true).apply { setPadding(dp(12), 0, 0, 0) })
        body.addView(brand)
        label("스터디 준비를 한눈에", 16, false, muted)
        val spacer = View(this)
        body.addView(spacer, LinearLayout.LayoutParams(1, dp(52)))
        val email = input("이메일 주소", type = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = passwordInput()
        button("로그인") {
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (e.isBlank() || p.isBlank()) return@button toast("이메일과 비밀번호를 입력해주세요.")
            auth!!.signInWithEmailAndPassword(e, p).addOnSuccessListener { appMain() }
                .addOnFailureListener { loginError(it) }
        }
        simpleLink("비밀번호를 잊으셨나요?  ›") {
            val address = email.text.toString().trim()
            if (address.isBlank()) return@simpleLink toast("먼저 이메일 주소를 입력해주세요.")
            auth!!.sendPasswordResetEmail(address)
                .addOnSuccessListener {
                    AlertDialog.Builder(this).setTitle("메일 확인")
                        .setMessage("비밀번호 재설정 메일을 요청했어요. 받은편지함과 스팸함을 확인해주세요.")
                        .setPositiveButton("확인", null).show()
                }
                .addOnFailureListener { error(it) }
        }
        section("처음 이용하시나요?")
        simpleLink("이메일과 새 비밀번호를 입력한 뒤 회원가입  ›") {
            val e = email.text.toString().trim()
            val p = password.text.toString()
            if (e.isBlank() || p.length < 6) return@simpleLink toast("이메일과 6자 이상 비밀번호를 입력해주세요.")
            auth!!.createUserWithEmailAndPassword(e, p).addOnSuccessListener {
                FirebaseFirestore.getInstance().collection("users").document(repo().uid).set(
                    mapOf("email" to e, "name" to e.substringBefore('@'))
                ).addOnCompleteListener { appMain() }
            }.addOnFailureListener { error(it) }
        }
    }

    private fun appMain() {
        page = "main"
        currentStudy = null
        currentWeek = null
        val nickname = auth?.currentUser?.email?.substringBefore('@')?.replaceFirstChar { it.uppercase() } ?: "사용자"
        val token = screen("PassLog", false)
        label("안녕하세요, ${nickname}님", 24, true)
        label("오늘 준비할 일을 먼저 확인해보세요.", 14, false, muted)
        section("마감이 가까운 내 할 일")
        val tasksBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(tasksBox)
        section("다음 모임")
        val meetingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(meetingsBox)
        section("내 스터디", "+ 만들기") { createStudy() }
        val studiesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(studiesBox)
        simpleLink("초대 코드로 스터디 참여하기  ›") { joinStudy() }
        simpleLink("로그아웃") { auth?.signOut(); login() }
        tasksBox.addView(summaryCard("할 일을 불러오는 중이에요", ""))
        meetingsBox.addView(summaryCard("모임을 불러오는 중이에요", ""))
        repo().myStudies { result ->
            if (!pending(token)) return@myStudies
            result.onFailure { error(it); return@myStudies }
            val studies = result.getOrThrow()
            studiesBox.removeAllViews()
            if (studies.isEmpty()) studiesBox.addView(summaryCard("참여한 스터디가 없어요", "스터디를 만들거나 초대 코드로 참여해주세요."))
            studies.forEach { study ->
                studiesBox.addView(summaryCard(study.name, study.goal.ifBlank { "목표를 확인해보세요." }, "스터디", { openStudy(study) }))
            }
            if (studies.isEmpty()) {
                tasksBox.removeAllViews(); meetingsBox.removeAllViews()
                tasksBox.addView(summaryCard("예정된 할 일이 없어요", "스터디에 참여하면 내 할 일이 여기에 모여요."))
                meetingsBox.addView(summaryCard("예정된 모임이 없어요", "등록된 다음 모임을 여기에 보여드려요."))
                return@myStudies
            }
            val allTasks = mutableListOf<Pair<Study, StudyTask>>()
            val allMeetings = mutableListOf<Pair<Study, Meeting>>()
            var remaining = studies.size * 2
            fun drawWhenReady() {
                remaining--
                if (remaining != 0 || !pending(token)) return
                tasksBox.removeAllViews(); meetingsBox.removeAllViews()
                allTasks.filter { !it.second.done && it.second.assigneeId == repo().uid }
                    .sortedBy { it.second.dueAt }.take(5).forEach { (study, task) ->
                        tasksBox.addView(summaryCard(task.title, "마감 ${date(task.dueAt)}", study.name, {
                            openStudy(study); showTasks()
                        }))
                    }
                allMeetings.filter { !it.second.cancelled && it.second.startsAt >= System.currentTimeMillis() }
                    .sortedBy { it.second.startsAt }.take(3).forEach { (study, meeting) ->
                        meetingsBox.addView(summaryCard(meeting.title, "${date(meeting.startsAt)} · ${meeting.place}", study.name, {
                            openStudy(study); showMeetings()
                        }))
                    }
                if (tasksBox.childCount == 0) tasksBox.addView(summaryCard("예정된 할 일이 없어요", "지금은 마감이 남은 내 할 일이 없어요."))
                if (meetingsBox.childCount == 0) meetingsBox.addView(summaryCard("예정된 모임이 없어요", "새 모임이 등록되면 여기에 보여드려요."))
            }
            studies.forEach { study ->
                repo().tasks(study.id) { r -> r.onSuccess { list -> allTasks.addAll(list.map { study to it }) }.onFailure { error(it) }; drawWhenReady() }
                repo().meetings(study.id) { r -> r.onSuccess { list -> allMeetings.addAll(list.map { study to it }) }.onFailure { error(it) }; drawWhenReady() }
            }
        }
    }

    private fun lineCard(title: String, detail: String, click: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = cardBackground()
            addView(text(title, 15, true))
            if (detail.isNotBlank()) addView(text(detail, 12, false, muted))
            setOnClickListener { click() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }

    private fun createStudy() {
        page = "create"
        screen("새 스터디 만들기")
        val name = input("스터디 이름")
        val goal = input("학습 목표")
        button("스터디 만들기") {
            if (name.text.isBlank()) return@button toast("스터디 이름을 입력해주세요.")
            repo().createStudy(name.text.toString().trim(), goal.text.toString().trim()) { result ->
                result.onSuccess { created ->
                    currentStudy = created
                    screen("스터디가 만들어졌어요")
                    label(created.name, 20, true)
                    label("초대 코드: ${created.id}")
                    button("코드 복사") { copy(created.id) }
                    button("스터디 홈으로") { openStudy(created) }
                }.onFailure { error(it) }
            }
        }
    }

    private fun joinStudy() {
        page = "join"
        screen("초대 코드로 참여")
        val code = input("방장에게 받은 코드")
        button("스터디 확인") {
            val value = code.text.toString().trim()
            if (value.isBlank()) return@button toast("코드를 입력해주세요.")
            repo().previewStudy(value) { result ->
                result.onSuccess { preview ->
                    AlertDialog.Builder(this).setTitle(preview.name)
                        .setMessage("이 스터디에 참여할까요?\n${preview.goal}")
                        .setNegativeButton("취소", null)
                        .setPositiveButton("참여") { _, _ ->
                            repo().joinStudy(value) { joined ->
                                joined.onSuccess { openStudy(it) }.onFailure { error(it) }
                            }
                        }.show()
                }.onFailure { error(it) }
            }
        }
    }

    private fun openStudy(study: Study) {
        currentStudy = study
        currentWeek = null
        studyHome()
    }

    private fun studyHome() {
        page = "study"
        val study = selected()
        val token = screen(study.name)
        label(study.goal.ifBlank { "함께 준비하는 스터디" }, 14, false, muted)
        section("이번 주 목표", "전체 보기") { showWeeks() }
        val goalBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(goalBox)
        section("내 할 일", "전체 보기") { showTasks() }
        val taskBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(taskBox)
        section("다음 모임", "일정 보기") { showMeetings() }
        val meetingBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(meetingBox)
        section("공지")
        card(if (study.notice.isBlank()) "등록된 공지가 없어요." else study.notice)
        if (owner()) simpleLink("공지 수정  ›") {
            form("공지 수정", listOf("공지 내용" to study.notice)) { values ->
                repo().saveNotice(study.id, values[0]) { result ->
                    result.onSuccess { currentStudy = study.copy(notice = values[0]); studyHome() }.onFailure { error(it) }
                }
            }
        }
        simpleLink("초대 코드 보기·복사  ›") {
            AlertDialog.Builder(this).setTitle("초대 코드").setMessage(study.id)
                .setPositiveButton("복사") { _, _ -> copy(study.id) }.setNegativeButton("닫기", null).show()
        }
        repo().weeks(study.id) { result ->
            if (!pending(token)) return@weeks
            result.onSuccess { list ->
                val latest = list.firstOrNull()
                currentWeek = latest
                goalBox.removeAllViews()
                goalBox.addView(if (latest == null) summaryCard("등록된 목표가 없어요", "방장이 이번 주 목표를 등록하면 표시돼요.", click = { showWeeks() })
                else summaryCard(latest.goal, latest.scope, "${latest.number}주차", { showWeeks() }))
            }.onFailure { error(it) }
        }
        repo().tasks(study.id) { result ->
            if (!pending(token)) return@tasks
            result.onSuccess { list ->
                taskBox.removeAllViews()
                val mine = list.filter { it.assigneeId == repo().uid && !it.done }.sortedBy { it.dueAt }.take(3)
                if (mine.isEmpty()) taskBox.addView(summaryCard("미완료 할 일이 없어요", "준비를 마쳤거나 아직 배정된 일이 없어요."))
                mine.forEach { taskBox.addView(summaryCard(it.title, "${date(it.dueAt)}까지", "내 할 일", { showTasks() })) }
            }.onFailure { error(it) }
        }
        repo().meetings(study.id) { result ->
            if (!pending(token)) return@meetings
            result.onSuccess { list ->
                meetingBox.removeAllViews()
                val next = list.firstOrNull { !it.cancelled && it.startsAt >= System.currentTimeMillis() }
                meetingBox.addView(if (next == null) summaryCard("예정된 모임이 없어요", "모임이 등록되면 표시돼요.")
                else summaryCard(next.title, "${date(next.startsAt)} · ${next.place}", "다음 모임", { showMeetings() }))
            }.onFailure { error(it) }
        }
    }

    private fun showWeeks() {
        page = "weeks"
        val study = selected()
        val token = screen("주차 목표")
        if (owner()) button("+ 주차 등록") { weekDialog(null) }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().weeks(study.id) { result ->
            if (!pending(token)) return@weeks
            result.onSuccess { list ->
                listBox.removeAllViews()
                if (list.isEmpty()) listBox.addView(text("등록된 주차가 없어요.", 14, false, muted))
                list.forEach { week ->
                    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    listBox.addView(panel)
                    panel.addView(lineCard("${week.number}주차 · ${week.goal}", week.scope) { currentWeek = week; showWeekDetail() })
                    if (owner()) panel.addView(text("목표 수정", 13, true, teal).apply {
                        setPadding(dp(8), 0, 0, dp(12)); setOnClickListener { weekDialog(week) }
                    })
                }
            }.onFailure { error(it) }
        }
    }

    private fun showWeekDetail() {
        page = "week"
        val week = checkNotNull(currentWeek)
        val token = screen("${week.number}주차 목표")
        card(week.goal, "학습 범위: ${week.scope}")
        val rate = text("할 일 완료율 계산 중...", 16, true, teal)
        body.addView(rate)
        button("할 일 목록 보기") { showTasks() }
        repo().tasks(selected().id) { result ->
            if (!pending(token)) return@tasks
            result.onSuccess { list ->
                val relevant = list.filter { it.weekId == week.id }
                rate.text = if (relevant.isEmpty()) "할 일 없음" else
                    "할 일 완료율 ${relevant.count { it.done } * 100 / relevant.size}% (${relevant.count { it.done }}/${relevant.size})"
            }.onFailure { error(it) }
        }
    }

    private fun showTasks() {
        page = "tasks"
        val study = selected()
        val token = screen("할 일")
        label(study.name, 14, false, muted)
        if (owner()) button("+ 할 일 추가") {
            repo().weeks(study.id) { result -> result.onSuccess { taskDialog(null, it) }.onFailure { error(it) } }
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().tasks(study.id) { result ->
            if (!pending(token)) return@tasks
            result.onSuccess { list ->
                listBox.removeAllViews()
                val visible = currentWeek?.let { week -> list.filter { it.weekId == week.id } } ?: list
                if (visible.isEmpty()) listBox.addView(text("등록된 할 일이 없어요.", 14, false, muted))
                visible.forEach { task ->
                    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    listBox.addView(panel)
                    panel.addView(lineCard("${if (task.done) "✓" else "○"} ${task.title}",
                        "${task.assigneeName} · ${date(task.dueAt)} · ${if (task.done) "완료" else "진행 중"}") {
                        if (task.assigneeId == repo().uid) {
                            repo().setTaskDone(study.id, task.id, !task.done) { changed ->
                                changed.onSuccess { showTasks() }.onFailure { error(it) }
                            }
                        } else toast("담당자만 완료 상태를 바꿀 수 있어요.")
                    })
                    if (owner()) panel.addView(text("내용 수정", 13, true, teal).apply {
                        setPadding(dp(8), 0, 0, dp(12))
                        setOnClickListener {
                            repo().weeks(study.id) { result -> result.onSuccess { taskDialog(task, it) }.onFailure { error(it) } }
                        }
                    })
                }
            }.onFailure { error(it) }
        }
    }

    private fun showMeetings() {
        page = "meetings"
        val study = selected()
        val token = screen("모임 일정")
        if (owner()) button("+ 일정 추가") { meetingDialog(null) }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().meetings(study.id) { result ->
            if (!pending(token)) return@meetings
            result.onSuccess { list ->
                listBox.removeAllViews()
                if (list.isEmpty()) listBox.addView(text("등록된 모임이 없어요.", 14, false, muted))
                list.forEach { meeting -> listBox.addView(lineCard(meeting.title,
                    "${date(meeting.startsAt)} ~ ${date(meeting.endsAt)}\n${meeting.place}") {
                    if (owner()) meetingDialog(meeting)
                    else if (meeting.place.startsWith("https://")) openUrl(meeting.place)
                }) }
            }.onFailure { error(it) }
        }
    }

    private fun showMaterials() {
        page = "materials"
        val study = selected()
        val token = screen("자료")
        button("+ 자료 링크 등록") {
            repo().weeks(study.id) { result -> result.onSuccess { materialDialog(null, it) }.onFailure { error(it) } }
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().materials(study.id) { result ->
            if (!pending(token)) return@materials
            result.onSuccess { list ->
                listBox.removeAllViews()
                if (list.isEmpty()) listBox.addView(text("등록된 자료가 없어요.", 14, false, muted))
                list.forEach { material ->
                    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    listBox.addView(panel)
                    panel.addView(lineCard(material.title,
                        "${if (material.weekNumber > 0) "${material.weekNumber}주차 · " else ""}${material.url}") {
                        openUrl(material.url)
                    })
                    if (material.authorId == repo().uid || owner()) panel.addView(text("자료 수정", 13, true, teal).apply {
                        setPadding(dp(8), 0, 0, dp(12))
                        setOnClickListener {
                            repo().weeks(study.id) { r -> r.onSuccess { materialDialog(material, it) }.onFailure { error(it) } }
                        }
                    })

                    if (material.authorId == repo().uid || owner()) {
                        panel.addView(text("자료 삭제", 13, true, Color.RED).apply {
                            setPadding(dp(8), 0, 0, dp(12))
                            setOnClickListener {
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("자료 삭제")
                                    .setMessage("이 자료를 삭제하시겠습니까?")
                                    .setNegativeButton("취소", null)
                                    .setPositiveButton("삭제") { _, _ ->
                                        repo().deleteMaterial(study.id, material.id) { result ->
                                            result.onSuccess {
                                                toast("자료가 삭제되었습니다.")
                                                showMaterials()
                                            }.onFailure { error(it) }
                                        }
                                    }
                                    .show()
                            }
                        })
                    }
                }
            }.onFailure { error(it) }
        }
    }

    private fun form(title: String, labels: List<Pair<String, String>>, save: (List<String>) -> Unit) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(4))
        }
        val inputs = labels.map { (hint, value) ->
            EditText(this).apply {
                this.hint = hint
                setText(value)
                textSize = 14f
                setSingleLine(true)
                layout.addView(this)
            }
        }
        AlertDialog.Builder(this).setTitle(title).setView(layout)
            .setNegativeButton("취소", null)
            .setPositiveButton("저장") { _, _ -> save(inputs.map { it.text.toString().trim() }) }
            .show()
    }

    private fun weekDialog(existing: StudyWeek?) {
        form(if (existing == null) "주차 등록" else "주차 수정", listOf(
            "주차 번호" to (existing?.number?.toString() ?: "1"),
            "이번 주 목표" to (existing?.goal ?: ""),
            "학습 범위" to (existing?.scope ?: ""),
        )) { values ->
            val number = values[0].toIntOrNull()
            if (number == null || number < 1 || values[1].isBlank()) return@form toast("주차 번호와 목표를 확인해주세요.")
            repo().saveWeek(selected().id, existing?.id, number, values[1], values[2]) { result ->
                result.onSuccess { showWeeks() }.onFailure { error(it) }
            }
        }
    }

    private fun taskDialog(existing: StudyTask?, weeks: List<StudyWeek>) {
        if (weeks.isEmpty()) return toast("먼저 주차 목표를 등록해주세요.")
        repo().members(selected().id) { result ->
            result.onSuccess { members ->
                if (members.isEmpty()) return@onSuccess toast("구성원 정보를 불러오지 못했어요.")
                val selectedWeek = weeks.indexOfFirst { it.id == existing?.weekId }.coerceAtLeast(0)
                val selectedMember = members.indexOfFirst { it.uid == existing?.assigneeId }.coerceAtLeast(0)
                val names = weeks.map { "${it.number}주차" }.toTypedArray()
                AlertDialog.Builder(this).setTitle("주차 선택").setSingleChoiceItems(names, selectedWeek) { dialog, index ->
                    dialog.dismiss()
                    val memberNames = members.map { it.name }.toTypedArray()
                    AlertDialog.Builder(this).setTitle("담당자 선택")
                        .setSingleChoiceItems(memberNames, selectedMember) { next, memberIndex ->
                            next.dismiss()
                            form(if (existing == null) "할 일 등록" else "할 일 수정", listOf(
                                "할 일 내용" to (existing?.title ?: ""),
                                "마감일 (yyyy-MM-dd HH:mm)" to (existing?.dueAt?.let { timestampInput(it) } ?: defaultDate()),
                            )) { values ->
                                val due = parseDate(values[1])
                                if (values[0].isBlank() || due == null) return@form toast("내용과 마감일을 확인해주세요.")
                                repo().saveTask(selected().id, existing?.id, weeks[index].id,
                                    values[0], members[memberIndex], due) { saved ->
                                    saved.onSuccess { showTasks() }.onFailure { error(it) }
                                }
                            }
                        }.show()
                }.show()
            }.onFailure { error(it) }
        }
    }

    private fun meetingDialog(existing: Meeting?) {
        form(if (existing == null) "일정 추가" else "일정 수정", listOf(
            "모임 제목" to (existing?.title ?: ""),
            "시작 (yyyy-MM-dd HH:mm)" to (existing?.startsAt?.let { timestampInput(it) } ?: defaultDate()),
            "종료 (yyyy-MM-dd HH:mm)" to (existing?.endsAt?.let { timestampInput(it) } ?: defaultDate()),
            "장소 또는 https:// 접속 링크" to (existing?.place ?: ""),
        )) { values ->
            val start = parseDate(values[1]); val end = parseDate(values[2])
            if (values[0].isBlank() || start == null || end == null || end <= start)
                return@form toast("제목과 시작·종료 시간을 확인해주세요.")
            repo().saveMeeting(selected().id, existing?.id, values[0], start, end, values[3]) { result ->
                result.onSuccess { showMeetings() }.onFailure { error(it) }
            }
        }
    }

    private fun materialDialog(existing: MaterialLink?, weeks: List<StudyWeek>) {
        if (weeks.isEmpty()) return toast("먼저 주차 목표를 등록해주세요.")
        val selectedWeek = weeks.indexOfFirst { it.id == existing?.weekId }.coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle("주차 선택")
            .setSingleChoiceItems(weeks.map { "${it.number}주차" }.toTypedArray(), selectedWeek) { dialog, index ->
                dialog.dismiss()
                form(if (existing == null) "자료 등록" else "자료 수정", listOf(
                    "자료 제목" to (existing?.title ?: ""),
                    "https:// 공유 링크" to (existing?.url ?: ""),
                )) { values ->
                    if (values[0].isBlank() || !validHttps(values[1]))
                        return@form toast("제목과 https:// 공유 링크를 확인해주세요.")
                    repo().saveMaterial(selected().id, existing?.id, weeks[index].id,
                        weeks[index].number, values[0], values[1]) { result ->
                        result.onSuccess { showMaterials() }.onFailure { error(it) }
                    }
                }
            }.show()
    }

    private fun timestampInput(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(ms))
    private fun validHttps(raw: String) = Uri.parse(raw).let { it.scheme == "https" && !it.host.isNullOrBlank() }
    private fun openUrl(raw: String) {
        if (!validHttps(raw)) return toast("열 수 있는 공유 링크가 아니에요.")
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(raw))) }
        catch (_: Exception) { toast("링크를 열 앱을 찾지 못했어요.") }
    }
    private fun copy(value: String) {
        (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("초대 코드", value))
        toast("초대 코드를 복사했어요.")
    }
    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()
    private fun goBack() {
        when (page) {
            "main", "login" -> Unit
            "create", "join", "study" -> appMain()
            "week", "tasks" -> showWeeks()
            else -> studyHome()
        }
    }
    @Deprecated("Use onBackPressedDispatcher for newer navigation")
    override fun onBackPressed() = goBack()
}
