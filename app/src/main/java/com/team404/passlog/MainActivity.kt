package com.team404.passlog

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Matrix
import android.animation.ValueAnimator
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.text.InputType
import android.text.Editable
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.text.ParsePosition
import java.time.LocalDate
import java.time.ZoneId
import java.time.LocalDateTime
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter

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
    private var taskFilter = "전체"
    private var myTaskFilter = "전체"
    private var taskReturnPage = "study"
    private val seoul = ZoneId.of("Asia/Seoul")
    private var calendarWeek = LocalDate.now(seoul).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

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
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (page == "main" || page == "login") finish() else goBack()
            }
        })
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
        root.addView(header)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(28))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        if (page in listOf("main", "studyList", "study", "weeks", "week", "tasks", "meetings", "calendar", "materialStudies", "materials")) addBottomNav()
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
            "studyList", "study", "weeks", "week", "tasks" -> 1
            "meetings", "calendar" -> 2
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
                        1 -> showStudyList()
                        2 -> showCalendar()
                        3 -> showMaterialStudies()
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
    private fun parseDate(value: String): Long? {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).apply { isLenient = false }
        val position = ParsePosition(0)
        val parsed = format.parse(value, position)
        return if (position.index == value.length) parsed?.time else null
    }
    private fun dayStart(value: String): Long? = try {
        LocalDate.parse(value).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    } catch (_: Exception) { null }
    private fun dayText(value: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.KOREA).format(Date(value))
    private fun online(): Boolean {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val connected = manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (!connected) toast("인터넷 연결을 확인한 뒤 다시 시도해주세요.")
        return connected
    }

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
        val progressBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = cardBackground()
        }
        body.addView(progressBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        progressBox.addView(text("완료율", 13, true, teal).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(5), dp(14), dp(5))
            background = cardBackground(Color.rgb(226, 244, 242))
        }, LinearLayout.LayoutParams(-2, -2))
        val progress = CompletionRing()
        progressBox.addView(progress, LinearLayout.LayoutParams(dp(170), dp(170)))
        val progressDetail = text("내 할 일을 불러오는 중이에요.", 13, false, muted).apply { gravity = Gravity.CENTER }
        progressBox.addView(progressDetail)
        section("마감이 가까운 내 할 일")
        val tasksBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(tasksBox)
        section("다음 모임")
        val meetingsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(meetingsBox)
        simpleLink("로그아웃") { auth?.signOut(); currentStudy = null; currentWeek = null; login() }
        tasksBox.addView(summaryCard("할 일을 불러오는 중이에요", ""))
        meetingsBox.addView(summaryCard("모임을 불러오는 중이에요", ""))
        repo().myStudies { result ->
            if (!pending(token)) return@myStudies
            result.onFailure { progressDetail.text = "완료율을 불러오지 못했어요."; error(it); return@myStudies }
            val studies = result.getOrThrow()
            if (studies.isEmpty()) {
                progressDetail.text = "배정된 할 일이 없어요."
                progress.setProgress(0)
                tasksBox.removeAllViews(); meetingsBox.removeAllViews()
                tasksBox.addView(summaryCard("현재 진행할 내 할 일이 없어요.", "스터디에 참여하면 배정된 할 일을 확인할 수 있어요."))
                meetingsBox.addView(summaryCard("예정된 모임이 없어요", "등록된 다음 모임을 여기에 보여드려요."))
                return@myStudies
            }
            val allTasks = mutableListOf<Pair<Study, StudyTask>>()
            val allMeetings = mutableListOf<Pair<Study, Meeting>>()
            var taskLoadFailed = false
            var remaining = studies.size * 2
            fun drawWhenReady() {
                remaining--
                if (remaining != 0 || !pending(token)) return
                tasksBox.removeAllViews(); meetingsBox.removeAllViews()
                if (taskLoadFailed) progressDetail.text = "완료율을 불러오지 못했어요."
                else {
                    val mine = allTasks.map { it.second }.filter { it.assigneeId == repo().uid }
                    val completed = mine.count { it.done }
                    progressDetail.text = if (mine.isEmpty()) "배정된 할 일이 없어요." else "내 할 일 $completed / ${mine.size} 완료"
                    progress.setProgress(if (mine.isEmpty()) 0 else completed * 100 / mine.size)
                }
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
                if (tasksBox.childCount == 0) {
                    tasksBox.addView(
                        summaryCard(
                            "현재 진행할 내 할 일이 없어요.",
                            "새로운 할 일이 배정되면 여기에 표시됩니다."
                        )
                    )
                }
                if (meetingsBox.childCount == 0) meetingsBox.addView(summaryCard("예정된 모임이 없어요", "새 모임이 등록되면 여기에 보여드려요."))
            }
            studies.forEach { study ->
                repo().tasks(study.id) { r -> r.onSuccess { list -> allTasks.addAll(list.map { study to it }) }.onFailure { taskLoadFailed = true; error(it) }; drawWhenReady() }
                repo().meetings(study.id) { r -> r.onSuccess { list -> allMeetings.addAll(list.map { study to it }) }.onFailure { error(it) }; drawWhenReady() }
            }
        }
    }

    private inner class CompletionRing : View(this) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var shown = 0f
        private var available = false

        fun setProgress(percent: Int) {
            available = true
            ValueAnimator.ofFloat(0f, percent.coerceIn(0, 100).toFloat()).apply {
                duration = 700
                addUpdateListener { shown = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val radius = minOf(width, height) * 0.35f
            val stroke = dp(12).toFloat()
            val bounds = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            paint.strokeCap = Paint.Cap.ROUND
            paint.shader = null
            paint.color = Color.rgb(225, 230, 231)
            canvas.drawCircle(cx, cy, radius, paint)
            if (shown > 0f) {
                val gradient = SweepGradient(cx, cy, intArrayOf(Color.rgb(173, 238, 219), Color.rgb(8, 156, 145), Color.rgb(173, 238, 219)), null)
                gradient.setLocalMatrix(Matrix().apply { setRotate(-90f, cx, cy) })
                paint.shader = gradient
                canvas.drawArc(bounds, -90f, shown * 3.6f, false, paint)
                paint.shader = null
                val angle = Math.toRadians((shown * 3.6 - 90.0))
                val x = cx + radius * kotlin.math.cos(angle).toFloat()
                val y = cy + radius * kotlin.math.sin(angle).toFloat()
                canvas.save()
                canvas.rotate(shown * 3.6f, x, y)
                paint.style = Paint.Style.FILL
                paint.color = teal
                val arrow = Path().apply {
                    moveTo(x + dp(10), y)
                    lineTo(x - dp(6), y - dp(7))
                    lineTo(x - dp(3), y)
                    lineTo(x - dp(6), y + dp(7))
                    close()
                }
                canvas.drawPath(arrow, paint)
                canvas.restore()
            }
            paint.shader = null
            paint.style = Paint.Style.FILL
            paint.color = ink
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = dp(29).toFloat()
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(if (available) "${shown.toInt()}%" else "—", cx, cy - (paint.ascent() + paint.descent()) / 2, paint)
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
        val create = button("스터디 만들기") {}
        create.setOnClickListener {
            if (name.text.isBlank() || goal.text.isBlank()) return@setOnClickListener toast("스터디 이름과 목표를 입력해주세요.")
            if (!online()) return@setOnClickListener
            create.isEnabled = false
            repo().createStudy(name.text.toString().trim(), goal.text.toString().trim()) { result ->
                result.onSuccess { created ->
                    currentStudy = created
                    screen("스터디가 만들어졌어요")
                    label(created.name, 20, true)
                    label("초대 코드: ${created.id}")
                    button("코드 복사") { copy(created.id) }
                    button("스터디 홈으로") { openStudy(created) }
                }.onFailure { create.isEnabled = true; error(it) }
            }
        }
    }

    private fun joinStudy() {
        page = "join"
        screen("초대 코드로 참여")
        val code = input("방장에게 받은 코드")
        val check = button("스터디 확인") {}
        check.setOnClickListener {
            val value = code.text.toString().trim()
            if (value.isBlank()) return@setOnClickListener toast("코드를 입력해주세요.")
            if (!online()) return@setOnClickListener
            check.isEnabled = false
            repo().previewStudy(value) { result ->
                check.isEnabled = true
                result.onSuccess { preview ->
                    AlertDialog.Builder(this).setTitle(preview.name)
                        .setMessage("이 스터디에 참여할까요?\n${preview.goal}")
                        .setNegativeButton("취소", null)
                        .setPositiveButton("참여") { _, _ ->
                            check.isEnabled = false
                            repo().joinStudy(value) { joined ->
                                check.isEnabled = true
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
        taskFilter = "전체"
        myTaskFilter = "전체"
        studyHome()
    }

    private fun showDeletedStudies() {
        page = "deletedStudies"
        val token = screen("삭제한 스터디")
        label("내가 방장인 스터디만 복구할 수 있습니다.", 14, false, muted)
        repo().myStudies(deletedOnly = true) { result ->
            if (!pending(token)) return@myStudies
            result.onSuccess { list ->
                if (list.isEmpty()) label("삭제한 스터디가 없어요.")
                list.forEach { study ->
                    card(study.name, "기록 보관 중")
                    button("${study.name} 복구") {
                        confirmAction("스터디 복구", "${study.name}을 복구할까요? 기존 멤버와 기록이 다시 표시됩니다.") { finish ->
                            repo().setStudyDeleted(study, false) { r -> r.onSuccess { appMain() }; finish(r) }
                        }
                    }
                }
            }.onFailure { error(it) }
        }
    }

    private fun showStudyList() {
        page = "studyList"
        currentStudy = null
        currentWeek = null
        val token = screen("내 스터디")
        label("참여 중인 스터디를 선택해주세요.", 14, false, muted)
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        listBox.addView(text("스터디를 불러오는 중이에요.", 14, false, muted))
        repo().myStudies { result ->
            if (!pending(token)) return@myStudies
            listBox.removeAllViews()
            result.onSuccess { studies ->
                if (studies.isEmpty()) listBox.addView(text("참여 중인 스터디가 없어요.", 14, false, muted))
                studies.forEach { study ->
                    listBox.addView(summaryCard(study.name, study.goal.ifBlank { "목표를 확인해보세요." }, "스터디") { openStudy(study) })
                }
            }.onFailure { error(it) }
        }
        button("+ 스터디 만들기") { createStudy() }
        simpleLink("초대 코드로 스터디 참여하기  ›") { joinStudy() }
        simpleLink("삭제한 스터디 · 복구  ›") { showDeletedStudies() }
    }

    private fun studyHome() {
        page = "study"
        val study = selected()
        val token = screen(study.name)
        label(study.goal.ifBlank { "함께 준비하는 스터디" }, 14, false, muted)
        simpleLink("참여 현황  ›") { showParticipation() }
        section("이번 주 목표", "전체 보기") { showWeeks() }
        val goalBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(goalBox)
        section("내 할 일", "전체 보기") {
            currentWeek = null
            taskFilter = "내 할 일"
            myTaskFilter = "전체"
            showTasks()
        }
        val taskBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(taskBox)
        section("다음 모임", "일정 보기") { showMeetings() }
        val meetingBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(meetingBox)
        section("공지")
        card(if (study.notice.isBlank()) "등록된 공지가 없어요." else study.notice)
        if (owner()) simpleLink("공지 수정  ›") {
            form("공지 수정", listOf("공지 내용" to study.notice)) { values, finish ->
                repo().saveNotice(study.id, values[0]) { result ->
                    result.onSuccess { currentStudy = study.copy(notice = values[0]); studyHome() }; finish(result)
                }
            }
        }
        simpleLink("초대 코드 보기·복사  ›") {
            fun showCode() {
                AlertDialog.Builder(this).setTitle("초대 코드").setMessage(study.id)
                    .setPositiveButton("복사") { _, _ -> copy(study.id) }.setNegativeButton("닫기", null).show()
            }
            if (owner()) repo().prepareInvite(study) { r -> r.onSuccess { showCode() }.onFailure { error(it) } }
            else showCode()
        }
        if (owner()) simpleLink("스터디 삭제") {
            confirmAction("스터디 삭제", "${study.name}을 삭제할까요?\n모든 멤버의 목록에서 빠지고 새 참여가 중단됩니다. 기록은 보관되며 방장이 삭제한 스터디에서 복구할 수 있습니다.") { finish ->
                repo().setStudyDeleted(study, true) { result -> result.onSuccess { appMain() }; finish(result) }
            }
        }
        repo().weeks(study.id) { result ->
            if (!pending(token)) return@weeks
            result.onSuccess { list ->
                val now = System.currentTimeMillis()
                val latest = list.firstOrNull { it.startAt > 0 && now >= it.startAt && now < it.endAt }
                currentWeek = latest
                goalBox.removeAllViews()
                goalBox.addView(if (latest == null) summaryCard("현재 기간의 목표가 없어요", "전체 보기에서 주차를 선택하거나 기간을 설정해주세요.", click = { showWeeks() })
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
                    panel.addView(lineCard("${week.number}주차 · ${week.goal}", week.scope + if (week.startAt > 0) "\n${dayText(week.startAt)} ~ ${dayText(week.endAt - 1)}" else "\n기간 미설정") { currentWeek = week; showWeekDetail() })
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
                rate.text = if (relevant.isEmpty()) "할 일 완료율 0% (등록된 할 일 없음)" else
                    "할 일 완료율 ${relevant.count { it.done } * 100 / relevant.size}% (${relevant.count { it.done }}/${relevant.size})"
            }.onFailure { error(it) }
        }
    }

    private fun showTasks() {
        if (page != "tasks") taskReturnPage = page
        page = "tasks"
        val study = selected()
        val token = screen("할 일")
        label(study.name, 14, false, muted)
        if (owner()) button("+ 할 일 추가") {
            repo().weeks(study.id) { result -> result.onSuccess { taskDialog(null, it) }.onFailure { error(it) } }
        }
        fun filterRow(label: String, options: List<String>, selected: String, choose: (String) -> Unit) {
            body.addView(text(label, 13, true, muted).apply { setPadding(0, dp(10), 0, dp(4)) })
            val row = LinearLayout(this)
            options.forEach { option ->
                row.addView(Button(this).apply {
                    text = option
                    textSize = 12f
                    isAllCaps = false
                    setTextColor(if (option == selected) Color.WHITE else ink)
                    background = cardBackground(if (option == selected) teal else Color.rgb(230, 233, 235))
                    setOnClickListener { choose(option); showTasks() }
                }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
            }
            body.addView(row)
        }
        filterRow("대상", listOf("전체 구성원", "내 할 일"),
            if (taskFilter == "내 할 일") "내 할 일" else "전체 구성원") {
            taskFilter = if (it == "내 할 일") "내 할 일" else "전체"
        }
        filterRow("상태", listOf("전체", "미완료", "완료"), myTaskFilter) { myTaskFilter = it }
        simpleLink(if (currentWeek == null) "주차 선택" else "모든 주차 보기") {
            if (currentWeek == null) showWeeks() else { currentWeek = null; showTasks() }
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().tasks(study.id) { result ->
            if (!pending(token)) return@tasks
            result.onSuccess { list ->
                listBox.removeAllViews()
                val visible = list.filter { task ->
                    (currentWeek == null || task.weekId == currentWeek?.id) &&
                        (taskFilter != "내 할 일" || task.assigneeId == repo().uid) &&
                        when (myTaskFilter) {
                            "미완료" -> !task.done
                            "완료" -> task.done
                            else -> true
                        }
                }
                if (visible.isEmpty()) {
                    val message = when {
                        taskFilter == "내 할 일" && myTaskFilter == "미완료" -> "나의 미완료 할 일이 없어요."
                        taskFilter == "내 할 일" && myTaskFilter == "완료" -> "내가 완료한 할 일이 없어요."
                        taskFilter == "내 할 일" -> "나에게 배정된 할 일이 없어요."
                        myTaskFilter == "미완료" -> "미완료 할 일이 없어요."
                        myTaskFilter == "완료" -> "완료된 할 일이 없어요."
                        else -> "등록된 할 일이 없어요."
                    }
                    listBox.addView(text(message, 14, false, muted))
                }
                visible.forEach { task ->
                    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    listBox.addView(panel)
                    var changing = false
                    panel.addView(lineCard("${if (task.done) "✓" else "○"} ${task.title}",
                        "${task.assigneeName} · ${task.role} · ${date(task.dueAt)} · ${if (task.done) "완료" else "진행 중"}") {
                        if (changing) return@lineCard
                        if (task.assigneeId == repo().uid && online()) {
                            changing = true
                            repo().setTaskDone(study.id, task.id, !task.done) { changed ->
                                changing = false
                                if (!pending(token)) return@setTaskDone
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
                    if (owner()) panel.addView(text("삭제", 13, true, Color.DKGRAY).apply {
                        setPadding(dp(8), dp(8), 0, dp(12))
                        setOnClickListener {
                            confirmAction("할 일 삭제", "${task.title} 항목을 삭제할까요?") { finish ->
                                repo().deleteTask(study.id, task.id) { r -> r.onSuccess { showTasks() }; finish(r) }
                            }
                        }
                    })
                }
            }.onFailure { error(it) }
        }
    }

    private fun showCalendar() {
        page = "calendar"
        val token = screen("일정")
        val area = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(area)
        area.addView(text("일정을 불러오는 중이에요.", 14, false, muted))
        repo().myStudies { studyResult ->
            if (!pending(token)) return@myStudies
            studyResult.onFailure { area.removeAllViews(); error(it) }
            studyResult.onSuccess { studies ->
                val events = mutableListOf<Pair<Study, Meeting>>()
                val tasks = mutableListOf<Pair<Study, StudyTask>>()
                var personal = emptyList<PersonalEvent>()
                var remaining = studies.size * 2 + 1
                var loadError: Throwable? = null
                fun finished() {
                    remaining--
                    if (remaining != 0 || !pending(token)) return
                    area.removeAllViews()
                    if (loadError != null) {
                        area.addView(text("일부 일정을 불러오지 못했어요. 인터넷 연결을 확인해주세요.", 14, false, muted))
                        area.addView(text("다시 불러오기", 14, true, teal).apply {
                            setPadding(0, dp(8), 0, dp(8)); setOnClickListener { showCalendar() }
                        })
                        return
                    }
                    val start = calendarWeek
                    val end = start.plusDays(6)
                    val header = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(8), dp(8), dp(8), dp(8)); setBackgroundColor(Color.DKGRAY)
                    }
                    val left = text("‹", 26, true, Color.WHITE).apply { gravity = Gravity.CENTER; setOnClickListener { calendarWeek = calendarWeek.minusWeeks(1); showCalendar() } }
                    val right = text("›", 26, true, Color.WHITE).apply { gravity = Gravity.CENTER; setOnClickListener { calendarWeek = calendarWeek.plusWeeks(1); showCalendar() } }
                    val month = if (start.monthValue == end.monthValue) "${start.year}년 ${start.monthValue}월" else "${start.monthValue}월 – ${end.monthValue}월"
                    header.addView(left, LinearLayout.LayoutParams(dp(36), -2))
                    header.addView(text(month, 16, true, Color.WHITE).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
                    header.addView(right, LinearLayout.LayoutParams(dp(36), -2))
                    area.addView(header)
                    val days = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setBackgroundColor(Color.WHITE)
                        dividerDrawable = GradientDrawable().apply { setColor(Color.rgb(225, 228, 230)); setSize(dp(1), dp(1)) }
                        showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
                    }
                    val names = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
                    for (i in 0..6) {
                        val date = start.plusDays(i.toLong())
                        val cell = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL; setPadding(dp(3), dp(8), dp(3), dp(8)); minimumHeight = dp(135)
                        }
                        cell.addView(text(names[i], 11, true, muted).apply { gravity = Gravity.CENTER })
                        cell.addView(text("${date.dayOfMonth}", 14, true, ink).apply {
                            gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(4))
                        })
                        events.filter { (_, m) -> m.startsAt > 0 && java.time.Instant.ofEpochMilli(m.startsAt).atZone(seoul).toLocalDate() == date }
                            .forEach { (study, meeting) -> cell.addView(text(meeting.title, 11, false, Color.BLACK).apply {
                                setPadding(0, dp(5), 0, 0); setOnClickListener { currentStudy = study; currentWeek = null; showMeetings() }
                            }) }
                        personal.filter { java.time.Instant.ofEpochMilli(it.startsAt).atZone(seoul).toLocalDate() == date }
                            .forEach { cell.addView(text(it.title, 11, false, Color.BLACK).apply { setPadding(0, dp(5), 0, 0) }) }
                        tasks.filter { (_, t) -> t.dueAt > 0 && java.time.Instant.ofEpochMilli(t.dueAt).atZone(seoul).toLocalDate() == date }
                            .forEach { (_, task) -> cell.addView(text("· ${task.title}", 11, false, Color.DKGRAY).apply { setPadding(0, dp(5), 0, 0) }) }
                        days.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
                    }
                    area.addView(days)
                    area.addView(text("+ 개인 일정 추가", 14, true, teal).apply {
                        gravity = Gravity.END; setPadding(0, dp(12), 0, dp(12)); setOnClickListener { personalEventDialog() }
                    })
                    val today = LocalDate.now(seoul)
                    fun dday(ms: Long): String {
                        val date = java.time.Instant.ofEpochMilli(ms).atZone(seoul).toLocalDate()
                        val daysLeft = ChronoUnit.DAYS.between(today, date)
                        return if (daysLeft == 0L) "D-Day" else "D-$daysLeft"
                    }
                    fun addDdayRow(title: String, time: Long) {
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(4), 0, dp(4))
                        }
                        row.addView(text(title, 13), LinearLayout.LayoutParams(0, -2, 1f))
                        row.addView(text(dday(time), 12, true, teal).apply {
                            gravity = Gravity.CENTER
                            setPadding(dp(10), dp(4), dp(10), dp(4))
                            background = cardBackground(Color.rgb(226, 244, 242))
                        })
                        area.addView(row)
                    }
                    area.addView(text("할 일", 17, true).apply { setPadding(0, dp(10), 0, dp(6)) })
                    val upcomingTasks = tasks.filter { (_, t) -> t.dueAt > 0 && !java.time.Instant.ofEpochMilli(t.dueAt).atZone(seoul).toLocalDate().isBefore(today) }.sortedBy { it.second.dueAt }.take(3)
                    if (upcomingTasks.isEmpty()) area.addView(text("다가오는 할 일이 없어요.", 13, false, muted))
                    upcomingTasks.forEach { (study, task) -> addDdayRow("${task.title} · ${study.name}", task.dueAt) }
                    area.addView(text("일정", 17, true).apply { setPadding(0, dp(14), 0, dp(6)) })
                    val upcoming = (events.map { (_, m) -> m.title to m.startsAt } + personal.map { it.title to it.startsAt })
                        .filter { it.second > 0 && !java.time.Instant.ofEpochMilli(it.second).atZone(seoul).toLocalDate().isBefore(today) }.sortedBy { it.second }.take(3)
                    if (upcoming.isEmpty()) area.addView(text("다가오는 일정이 없어요.", 13, false, muted))
                    upcoming.forEach { (title, time) -> addDdayRow(title, time) }
                }
                repo().personalEvents { result -> result.onSuccess { personal = it }.onFailure { loadError = it }; finished() }
                studies.forEach { study ->
                    repo().meetings(study.id) { result -> result.onSuccess { list -> events.addAll(list.filter { !it.cancelled }.map { study to it }) }.onFailure { loadError = it }; finished() }
                    repo().tasks(study.id) { result -> result.onSuccess { list -> tasks.addAll(list.filter { !it.done && it.assigneeId == repo().uid }.map { study to it }) }.onFailure { loadError = it }; finished() }
                }
            }
        }
    }

    private fun personalEventDialog() {
        form("개인 일정 추가", listOf("일정 제목" to "", "날짜와 시간" to ""), mapOf(1 to true)) { values, finish ->
            val date = try { LocalDateTime.parse(values[1], DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT)).atZone(seoul).toInstant().toEpochMilli() } catch (_: Exception) { null }
            if (values[0].isBlank() || date == null) {
                finish(Result.failure(IllegalArgumentException("제목과 날짜·시간을 확인해주세요.")))
            } else repo().addPersonalEvent(values[0], date) { result -> result.onSuccess { showCalendar() }; finish(result) }
        }
    }

    private fun showMeetings() {
        page = "meetings"
        val study = selected()
        val token = screen("모임 일정")
        label(study.name + (currentWeek?.let { " · ${it.number}주차" } ?: " · 모든 주차"), 14, false, muted)
        if (currentWeek != null) simpleLink("모든 주차의 일정 보기") { currentWeek = null; showMeetings() }
        simpleLink("가능 시간 응답·비교  ›") { showAvailability() }
        if (owner()) button("+ 일정 추가") {
            repo().weeks(study.id) { r -> r.onSuccess { meetingDialog(null, it) }.onFailure { error(it) } }
        }
        val showCancelled = CheckBox(this).apply { text = "취소된 일정 보기"; textSize = 14f; setTextColor(muted) }
        body.addView(showCancelled)
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().meetings(study.id) { result ->
            if (!pending(token)) return@meetings
            result.onSuccess { list ->
                fun drawMeetings() {
                listBox.removeAllViews()
                val visible = list.filter { (currentWeek == null || it.weekId == currentWeek?.id) && (showCancelled.isChecked || !it.cancelled) }
                if (visible.isEmpty()) listBox.addView(text("등록된 모임이 없어요.", 14, false, muted))
                visible.forEach { meeting ->
                    val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    listBox.addView(panel)
                    panel.addView(lineCard((if (meeting.cancelled) "[취소] " else "") + meeting.title,
                        "${date(meeting.startsAt)} ~ ${date(meeting.endsAt)}\n${meeting.place}") {
                        if (meeting.place.startsWith("https://")) openUrl(meeting.place)
                    })
                    if (!meeting.cancelled) panel.addView(text("출석 확인·기록  ›", 15, true, teal).apply {
                        setPadding(dp(8), dp(12), 0, dp(12))
                        setOnClickListener { showAttendance(meeting) }
                    })
                    if (owner() && !meeting.cancelled) {
                        panel.addView(text("일정 수정", 13, true, teal).apply {
                            setPadding(dp(8), dp(8), 0, dp(8))
                            setOnClickListener { repo().weeks(study.id) { r -> r.onSuccess { meetingDialog(meeting, it) }.onFailure { error(it) } } }
                        })
                        panel.addView(text("일정 취소", 13, true, Color.DKGRAY).apply {
                            setPadding(dp(8), dp(8), 0, dp(12))
                            setOnClickListener {
                                confirmAction("일정 취소", "${meeting.title} 모임을 취소할까요?") { finish ->
                                    repo().cancelMeeting(study.id, meeting.id) { r -> r.onSuccess { showMeetings() }; finish(r) }
                                }
                            }
                        })
                    }
                }
                }
                showCancelled.setOnCheckedChangeListener { _, _ -> drawMeetings() }
                drawMeetings()
            }.onFailure { error(it) }
        }
    }

    private fun showMaterialStudies() {
        page = "materialStudies"
        val token = screen("자료")
        label("자료를 볼 스터디를 선택해주세요.", 14, false, muted)
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        listBox.addView(text("스터디를 불러오는 중이에요.", 14, false, muted))
        repo().myStudies { result ->
            if (!pending(token)) return@myStudies
            listBox.removeAllViews()
            result.onSuccess { studies ->
                if (studies.isEmpty()) {
                    listBox.addView(text("참여 중인 스터디가 없어요.", 14, false, muted))
                }
                studies.forEach { study ->
                    listBox.addView(summaryCard(study.name, study.goal, "스터디", {
                        currentStudy = study
                        currentWeek = null
                        showMaterials()
                    }))
                }
            }.onFailure { error(it) }
        }
    }

    private fun showMaterials() {
        page = "materials"
        val study = selected()
        val token = screen("자료")
        label(study.name + (currentWeek?.let { " · ${it.number}주차" } ?: " · 모든 주차"), 14, false, muted)
        if (currentWeek != null) simpleLink("모든 주차의 자료 보기") { currentWeek = null; showMaterials() }
        val search = input("자료 제목 검색")
        button("+ 자료 링크 등록") {
            repo().weeks(study.id) { r -> r.onSuccess { materialDialog(null, it) }.onFailure { error(it) } }
        }
        val listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(listBox)
        repo().materials(study.id) { result ->
            if (!pending(token)) return@materials
            result.onSuccess { list ->
                fun draw() {
                    listBox.removeAllViews()
                    val visible = list.filter { (currentWeek == null || it.weekId == currentWeek?.id) &&
                        it.title.contains(search.text.toString().trim(), ignoreCase = true) }
                    if (visible.isEmpty()) listBox.addView(text("조건에 맞는 자료가 없어요.", 14, false, muted))
                    visible.groupBy { it.weekNumber }.toSortedMap().forEach { (weekNumber, materials) ->
                        listBox.addView(text("${weekNumber}주차", 20, true, Color.DKGRAY).apply {
                            setPadding(dp(8), dp(16), 0, dp(8))
                        })
                        materials.forEach { material ->
                            val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                            listBox.addView(panel)
                            val registered = if (material.createdAt > 0) date(material.createdAt) else "등록일 미기록"
                            panel.addView(lineCard(material.title,
                                "${material.authorName} · $registered\n${material.url}") { openUrl(material.url) })
                            if (material.authorId == repo().uid) {
                                panel.addView(text("자료 수정", 13, true, teal).apply {
                                    setPadding(dp(8), dp(8), 0, dp(8))
                                    setOnClickListener { repo().weeks(study.id) { r -> r.onSuccess { materialDialog(material, it) }.onFailure { error(it) } } }
                                })
                                panel.addView(text("자료 삭제", 13, true, Color.DKGRAY).apply {
                                    setPadding(dp(8), dp(8), 0, dp(12))
                                    setOnClickListener {
                                        confirmAction("자료 삭제", "${material.title} 자료를 삭제할까요?") { finish ->
                                            repo().deleteMaterial(study.id, material.id) { r -> r.onSuccess { showMaterials() }; finish(r) }
                                        }
                                    }
                                })
                            }
                        }
                    }
                }
                draw()
                search.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { draw() }
                    override fun afterTextChanged(s: Editable?) {}
                })
            }.onFailure { error(it) }
        }
    }

    private fun confirmAction(title: String, message: String, action: ((Result<Unit>) -> Unit) -> Unit) {
        val dialog = AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton("돌아가기", null).setPositiveButton("확인", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!online()) return@setOnClickListener
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                dialog.setCancelable(false)
                action { result ->
                    if (result.isSuccess) dialog.dismiss()
                    else {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                        dialog.setCancelable(true)
                        error(result.exceptionOrNull()!!)
                    }
                }
            }
        }
        dialog.show()
    }

    // 저장 성공 때만 닫아 실패 후 입력값을 유지한다.
    private fun form(title: String, labels: List<Pair<String, String>>, dateFields: Map<Int, Boolean> = emptyMap(),
                     save: (List<String>, (Result<Unit>) -> Unit) -> Unit) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(6), dp(20), dp(4))
        }
        val inputs = labels.mapIndexed { index, (hint, value) ->
            EditText(this).apply {
                this.hint = hint; setText(value); textSize = 14f; setSingleLine(true)
                val withTime = dateFields[index]
                if (withTime != null) {
                    layout.addView(text(hint, 13, true, muted).apply { setPadding(0, dp(10), 0, 0) })
                    this.hint = if (withTime) "날짜와 시간 선택" else "날짜 선택"
                    isFocusable = false
                    setOnClickListener {
                        val initial = try {
                            if (withTime) LocalDateTime.parse(text.toString(), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                            else LocalDate.parse(text.toString()).atStartOfDay()
                        } catch (_: Exception) { LocalDateTime.now(seoul) }
                        DatePickerDialog(this@MainActivity, { _, year, month, day ->
                            val selected = LocalDate.of(year, month + 1, day)
                            if (withTime) {
                                TimePickerDialog(this@MainActivity, { _, hour, minute ->
                                    setText(selected.atTime(hour, minute).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                                }, initial.hour, initial.minute, true).show()
                            } else setText(selected.toString())
                        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).show()
                    }
                }
                layout.addView(this)
                if (withTime != null && hint.contains("선택")) {
                    val dateInput = this
                    layout.addView(text("선택한 날짜 지우기", 12, false, teal).apply {
                        gravity = Gravity.END
                        setPadding(0, dp(4), 0, dp(4))
                        setOnClickListener { dateInput.setText("") }
                    })
                }
            }
        }
        val dialog = AlertDialog.Builder(this).setTitle(title)
            .setView(ScrollView(this).apply { addView(layout) })
            .setNegativeButton("취소", null).setPositiveButton("저장", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!online()) return@setOnClickListener
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                dialog.setCancelable(false)
                save(inputs.map { it.text.toString().trim() }) { result ->
                    if (result.isSuccess) dialog.dismiss()
                    else {
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                        dialog.setCancelable(true)
                        error(result.exceptionOrNull()!!)
                    }
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                if (inputs.map { it.text.toString() } == labels.map { it.second }) dialog.dismiss()
                else AlertDialog.Builder(this).setMessage("작성한 내용을 취소할까요?")
                    .setNegativeButton("계속 작성", null).setPositiveButton("취소") { _, _ -> dialog.dismiss() }.show()
            }
        }
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
    }

    private fun weekDialog(existing: StudyWeek?) {
        val today = LocalDate.now()
        form(if (existing == null) "주차 등록" else "주차 수정", listOf(
            "주차 번호" to (existing?.number?.toString() ?: "1"),
            "이번 주 목표" to (existing?.goal ?: ""),
            "학습 범위" to (existing?.scope ?: ""),
            "시작일" to (existing?.startAt?.takeIf { it > 0 }?.let { dayText(it) } ?: today.toString()),
            "종료일" to (existing?.endAt?.takeIf { it > 0 }?.let { dayText(it - 1) } ?: today.plusDays(6).toString()),
        ), mapOf(3 to false, 4 to false)) { values, finish ->
            val number = values[0].toIntOrNull()
            val start = dayStart(values[3]); val lastDay = dayStart(values[4])
            if (number == null || number < 1 || values[1].isBlank() || values[2].isBlank() ||
                start == null || lastDay == null || lastDay < start) {
                finish(Result.failure(IllegalArgumentException("번호·목표·범위와 시작일·종료일을 확인해주세요.")))
                return@form
            }
            val end = LocalDate.parse(values[4]).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            repo().saveWeek(selected().id, existing?.id, number, values[1], values[2], start, end) { r ->
                r.onSuccess { currentWeek = null; showWeeks() }; finish(r)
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
                                "역할 (선택: 발표·자료조사)" to (existing?.role ?: ""),
                                "마감일" to (existing?.dueAt?.let { timestampInput(it) } ?: defaultDate()),
                            ), mapOf(2 to true)) { values, finish ->
                                val due = parseDate(values[2])
                                if (values[0].isBlank() || due == null) {
                                    finish(Result.failure(IllegalArgumentException("내용과 마감일을 확인해주세요."))); return@form
                                }
                                repo().saveTask(selected().id, existing?.id, weeks[index].id,
                                    values[0], members[memberIndex], due, values[1]) { saved ->
                                    saved.onSuccess { showTasks() }; finish(saved)
                                }
                            }
                        }.show()
                }.show()
            }.onFailure { error(it) }
        }
    }

    private val responseLabels = arrayOf("미응답", "가능", "불가능")
    private val responseCodes = listOf("UNANSWERED", "AVAILABLE", "UNAVAILABLE")
    private val attendanceLabels = arrayOf("미기록", "출석", "지각", "결석")
    private val attendanceCodes = listOf("UNRECORDED", "PRESENT", "LATE", "ABSENT")

    private fun showAvailability() {
        page = "availability"
        val study = selected()
        val weekId = currentWeek?.id
        val token = screen("가능 시간 비교")
        label(currentWeek?.let { "${it.number}주차" } ?: "모든 주차")
        if (weekId != null) simpleLink("모든 주차 보기") { currentWeek = null; showAvailability() }
        if (owner()) button("+ 시간 후보 등록") {
            repo().weeks(study.id) { result ->
                result.onSuccess { weeks ->
                    if (weeks.isEmpty()) toast("먼저 주차 목표를 등록해주세요.")
                    else AlertDialog.Builder(this).setTitle("주차 선택")
                        .setItems(weeks.map { "${it.number}주차" }.toTypedArray()) { _, i ->
                            form("시간 후보 등록 (2~3개)", listOf(
                                "모임 제목" to "", "모임 장소 또는 온라인 접속 주소" to "", "후보 1 시작" to defaultDate(),
                                "후보 1 종료" to "", "후보 2 시작" to "", "후보 2 종료" to "",
                                "후보 3 시작 (선택)" to "", "후보 3 종료 (선택)" to "",
                            ), (2..7).associateWith { true }) { values, finish ->
                                val slots = mutableListOf<TimeCandidate>()
                                var valid = values[0].isNotBlank() && values[1].isNotBlank() &&
                                    (!values[1].contains("://") || validHttps(values[1]))
                                for (j in 0..2) {
                                    val startText = values[2 + j * 2]; val endText = values[3 + j * 2]
                                    if (j == 2 && startText.isBlank() && endText.isBlank()) continue
                                    val start = parseDate(startText); val end = parseDate(endText)
                                    if (start == null || end == null || end <= start) valid = false
                                    else slots.add(TimeCandidate(start, end))
                                }
                                if (!valid || slots.distinct().size != slots.size) {
                                    finish(Result.failure(IllegalArgumentException("제목·장소와 서로 다른 시간 후보 2~3개를 입력해주세요. 종료는 시작보다 뒤여야 합니다.")))
                                } else repo().createAvailability(study.id, values[0], weeks[i].id, slots, values[1]) { r ->
                                    r.onSuccess { showAvailability() }; finish(r)
                                }
                            }
                        }.show()
                }.onFailure { error(it) }
            }
        }
        repo().availability(study.id) { result ->
            if (!pending(token)) return@availability
            result.onSuccess { rounds ->
                val visible = rounds.filter { weekId == null || it.weekId == weekId }
                if (visible.isEmpty()) label("등록된 시간 후보가 없어요.")
                visible.forEach { round -> card(round.title, if (round.meetingId.isBlank()) "응답 중 · 눌러서 비교" else "일정 확정 · 응답 마감") { showAvailabilityDetail(round) } }
            }.onFailure { error(it) }
        }
    }

    private fun showAvailabilityDetail(round: Availability) {
        page = "availabilityDetail"
        val study = selected()
        val token = screen(round.title)
        label(if (round.meetingId.isBlank()) "가능·불가능을 선택한 뒤 저장해주세요." else "일정이 확정되어 응답을 마감했어요. 일정 화면에서 확인하세요.")
        card("모임 장소", round.place.ifBlank { "장소 미설정 · 방장이 먼저 장소를 등록해주세요." })
        if (round.place.isBlank() && round.meetingId.isBlank() && owner()) simpleLink("기존 후보에 장소 설정") {
            form("모임 장소 설정", listOf("모임 장소 또는 온라인 접속 주소" to "")) { values, finish ->
                if (values[0].isBlank() || (values[0].contains("://") && !validHttps(values[0]))) {
                    finish(Result.failure(IllegalArgumentException("장소 또는 올바른 접속 주소를 입력해주세요.")))
                } else repo().setAvailabilityPlace(study.id, round.id, values[0]) { r ->
                    r.onSuccess { showAvailabilityDetail(round.copy(place = values[0])) }; finish(r)
                }
            }
        }
        repo().members(study.id) { peopleResult ->
            if (!pending(token)) return@members
            peopleResult.onSuccess { people ->
                repo().responses(study.id, round.id) { result ->
                    if (!pending(token)) return@responses
                    result.onSuccess { answers ->
                        val mine = round.slots.indices.map { answers[repo().uid]?.getOrNull(it) ?: "UNANSWERED" }.toMutableList()
                        round.slots.forEachIndexed { index, slot ->
                            val available = people.count { answers[it.uid]?.getOrNull(index) == "AVAILABLE" }
                            val unavailable = people.count { answers[it.uid]?.getOrNull(index) == "UNAVAILABLE" }
                            card("후보 ${index + 1} · ${date(slot.start)}", "종료 ${date(slot.end)}\n가능 $available · 불가능 $unavailable · 미응답 ${people.size - available - unavailable}")
                            people.forEach { p ->
                                val state = answers[p.uid]?.getOrNull(index) ?: "UNANSWERED"
                                label("${p.name}: ${responseLabels[responseCodes.indexOf(state).coerceAtLeast(0)]}", 14)
                            }
                            if (round.meetingId.isBlank()) {
                                val change = button("내 응답: ${responseLabels[responseCodes.indexOf(mine[index]).coerceAtLeast(0)]}") {}
                                change.setOnClickListener {
                                    AlertDialog.Builder(this).setTitle("후보 ${index + 1} 내 응답")
                                        .setItems(responseLabels) { _, which -> mine[index] = responseCodes[which]; change.text = "내 응답: ${responseLabels[which]}" }.show()
                                }
                                if (owner() && round.place.isNotBlank()) {
                                    val confirm = button("후보 ${index + 1}로 모임 확정") {}
                                    confirm.setOnClickListener {
                                        if (online()) {
                                            confirm.isEnabled = false
                                            repo().confirmAvailability(study.id, round, index) { r ->
                                                confirm.isEnabled = true
                                                r.onSuccess { showMeetings() }.onFailure { error(it) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (round.meetingId.isBlank()) {
                            label("미응답은 불가능으로 처리하지 않습니다. 방장은 응답 수를 확인한 뒤 후보를 확정합니다.", 13, false, muted)
                            val save = button("내 응답 저장") {}
                            save.setOnClickListener {
                                if (online()) {
                                    save.isEnabled = false
                                    repo().saveResponse(study.id, round.id, mine.toList()) { r ->
                                        save.isEnabled = true
                                        r.onSuccess { showAvailabilityDetail(round) }.onFailure { error(it) }
                                    }
                                }
                            }
                        }
                    }.onFailure { error(it) }
                }
            }.onFailure { error(it) }
        }
    }

    private fun showAttendance(meeting: Meeting) {
        page = "attendance"
        val study = selected()
        val token = screen("출석 · ${meeting.title}")
        label("방장이 모임별로 출석을 기록합니다. 미기록은 결석이 아닙니다.", 14)
        repo().members(study.id) { peopleResult ->
            if (!pending(token)) return@members
            peopleResult.onSuccess { people ->
                repo().attendance(study.id, meeting.id) { result ->
                    if (!pending(token)) return@attendance
                    result.onSuccess { records ->
                        people.forEach { p ->
                            val status = attendanceCodes.indexOf(records[p.uid] ?: "UNRECORDED").coerceAtLeast(0)
                            card(p.name, attendanceLabels[status])
                            if (owner()) button("${p.name} 출석 변경") {
                                AlertDialog.Builder(this).setTitle(p.name).setItems(attendanceLabels) { _, which ->
                                    confirmAction("출석 저장", "${p.name}: ${attendanceLabels[which]}으로 저장할까요?") { finish ->
                                        repo().saveAttendance(study.id, meeting.id, p.uid, attendanceCodes[which]) { r ->
                                            r.onSuccess { showAttendance(meeting) }; finish(r)
                                        }
                                    }
                                }.show()
                            }
                        }
                    }.onFailure { error(it) }
                }
            }.onFailure { error(it) }
        }
    }

    private fun showParticipation() {
        page = "participation"
        val study = selected()
        val weekId = currentWeek?.id
        val token = screen("참여 현황")
        label(currentWeek?.let { "${it.number}주차" } ?: "전체 기간")
        button("집계할 주차 선택") {
            repo().weeks(study.id) { r -> r.onSuccess { weeks ->
                AlertDialog.Builder(this).setTitle("집계 범위")
                    .setItems((listOf("전체 기간") + weeks.map { "${it.number}주차" }).toTypedArray()) { _, index ->
                        currentWeek = if (index == 0) null else weeks[index - 1]; showParticipation()
                    }.show()
            }.onFailure { error(it) } }
        }
        label("취소한 모임은 제외합니다. 미기록에는 아직 출석을 기록하지 않은 모임도 포함됩니다.", 13, false, muted)
        repo().participation(study.id, weekId) { result ->
            if (!pending(token)) return@participation
            result.onSuccess { rows -> rows.forEach { row ->
                card(row.member.name, "출석 ${row.present} · 지각 ${row.late} · 결석 ${row.absent} · 미기록 ${row.unrecorded}\n할 일 완료 ${row.done}/${row.assigned}개 · 자료 등록 ${row.materials}개")
            } }.onFailure { error(it) }
        }
    }

    private fun meetingDialog(existing: Meeting?, weeks: List<StudyWeek>) {
        if (weeks.isEmpty()) return toast("먼저 주차 목표를 등록해주세요.")
        AlertDialog.Builder(this).setTitle("모임 주차 선택")
            .setSingleChoiceItems(weeks.map { "${it.number}주차" }.toTypedArray(),
                weeks.indexOfFirst { it.id == existing?.weekId }.coerceAtLeast(0)) { choice, index ->
                choice.dismiss()
                form(if (existing == null) "일정 추가" else "일정 수정", listOf(
                    "모임 제목" to (existing?.title ?: ""),
                    "시작" to (existing?.startsAt?.let { timestampInput(it) } ?: defaultDate()),
                    "종료" to (existing?.endsAt?.let { timestampInput(it) } ?: defaultDate()),
                    "장소 또는 https:// 접속 링크" to (existing?.place ?: ""),
                ), mapOf(1 to true, 2 to true)) { values, finish ->
                    val start = parseDate(values[1]); val end = parseDate(values[2])
                    if (values[0].isBlank() || start == null || end == null || end <= start || values[3].isBlank() ||
                        (values[3].contains("://") && !validHttps(values[3]))) {
                        finish(Result.failure(IllegalArgumentException("제목·시작/종료 시간·장소 또는 https 링크를 확인해주세요.")))
                        return@form
                    }
                    repo().saveMeeting(selected().id, existing?.id, values[0], start, end, values[3], weeks[index].id) { r ->
                        r.onSuccess { showMeetings() }; finish(r)
                    }
                }
            }.show()
    }

    private fun materialDialog(existing: MaterialLink?, weeks: List<StudyWeek>) {
        if (weeks.isEmpty()) return toast("먼저 주차 목표를 등록해주세요.")
        val selectedWeek = weeks.indexOfFirst { it.id == existing?.weekId }.coerceAtLeast(0)
        AlertDialog.Builder(this).setTitle("주차 선택")
            .setSingleChoiceItems(weeks.map { "${it.number}주차" }.toTypedArray(), selectedWeek) { dialog, index ->
                dialog.dismiss()
                form(if (existing == null) "자료 등록" else "자료 수정", listOf(
                    "자료 제목" to (existing?.title ?: ""),
                    "http:// 또는 https:// 공유 링크" to (existing?.url ?: ""),
                )) { values, finish ->
                    if (values[0].isBlank()) {
                        finish(Result.failure(IllegalArgumentException("자료 제목을 입력해주세요.")))
                        return@form
                    }

                    if (!validWebUrl(values[1]) ||
                        !android.util.Patterns.WEB_URL.matcher(values[1]).matches() ||
                        values[1].any { it.isWhitespace() }) {
                        finish(Result.failure(IllegalArgumentException("잘못된 자료 링크입니다. 올바른 http:// 또는 https:// 주소를 입력해주세요.")))
                        return@form
                    }
                    repo().saveMaterial(selected().id, existing?.id, weeks[index].id,
                        weeks[index].number, values[0], values[1]) { result ->
                        result.onSuccess { showMaterials() }; finish(result)
                    }
                }
            }.show()
    }

    private fun timestampInput(ms: Long) = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(ms))
    private fun validHttps(raw: String) = Uri.parse(raw).let { it.scheme == "https" && !it.host.isNullOrBlank() }
    private fun validWebUrl(raw: String) = Uri.parse(raw).let { it.scheme in listOf("http", "https") && !it.host.isNullOrBlank() }
    private fun openUrl(raw: String) {
        if (!validWebUrl(raw)) return toast("열 수 있는 공유 링크가 아니에요.")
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
            "create", "join", "studyList", "deletedStudies", "materialStudies", "calendar" -> appMain()
            "study" -> showStudyList()
            "materials" -> showMaterialStudies()
            "availability", "attendance" -> showMeetings()
            "availabilityDetail" -> showAvailability()
            "week" -> showWeeks()
            "tasks" -> when (taskReturnPage) {
                "week" -> if (currentWeek != null) showWeekDetail() else showWeeks()
                "main" -> appMain()
                else -> studyHome()
            }
            else -> studyHome()
        }
    }
}
