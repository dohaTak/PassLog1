package com.team404.passlog

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

data class Study(val id: String, val name: String, val goal: String, val ownerId: String, val notice: String = "", val deleted: Boolean = false)
data class StudyWeek(
    val id: String, val number: Int, val goal: String, val scope: String,
    val startAt: Long = 0L, val endAt: Long = 0L,
)
data class StudyTask(
    val id: String, val weekId: String, val title: String, val assigneeId: String,
    val assigneeName: String, val dueAt: Long, val done: Boolean, val role: String = "",
)
data class Meeting(
    val id: String, val title: String, val startsAt: Long, val endsAt: Long,
    val place: String, val cancelled: Boolean, val weekId: String = "",
)
data class MaterialLink(
    val id: String, val weekId: String, val weekNumber: Int, val title: String, val url: String,
    val authorId: String, val authorName: String = "", val createdAt: Long = 0L,
)
data class PersonalEvent(val title: String, val startsAt: Long)
data class TimeCandidate(val start: Long, val end: Long)
data class Availability(val id: String, val title: String, val weekId: String,
    val slots: List<TimeCandidate>, val meetingId: String, val place: String = "")
data class Participation(val member: Member, val present: Int, val late: Int, val absent: Int,
    val unrecorded: Int, val done: Int, val assigned: Int, val materials: Int)
data class Member(val uid: String, val name: String)

class PassLogRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) {
    val uid: String get() = auth.currentUser?.uid ?: ""
    private fun study(id: String) = db.collection("studies").document(id)

    fun createStudy(name: String, goal: String, callback: (Result<Study>) -> Unit) {
        val owner = uid
        if (owner.isBlank()) return callback(Result.failure(IllegalStateException("로그인이 필요합니다.")))
        val ref = db.collection("studies").document()
        val displayName = auth.currentUser?.email?.substringBefore('@') ?: "방장"
        val batch = db.batch()
        batch.set(ref, mapOf(
            "name" to name, "goal" to goal, "ownerId" to owner, "notice" to "",
            "createdAt" to FieldValue.serverTimestamp(),
        ))
        batch.set(db.collection("studyPreviews").document(ref.id), mapOf("name" to name))
        batch.set(ref.collection("members").document(owner), mapOf(
            "uid" to owner, "name" to displayName, "joinedAt" to FieldValue.serverTimestamp(),
        ))
        batch.set(db.collection("users").document(owner).collection("memberships").document(ref.id), mapOf(
            "studyId" to ref.id, "joinedAt" to FieldValue.serverTimestamp(),
        ))
        batch.commit().addOnSuccessListener { callback(Result.success(Study(ref.id, name, goal, owner))) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    // 가입 전에는 이름만 읽고, 참여 후에 내부 스터디 정보를 읽는다.
    fun previewStudy(code: String, callback: (Result<Study>) -> Unit) {
        db.collection("studyPreviews").document(code.trim()).get(Source.SERVER)
            .addOnSuccessListener { snap ->
                if (snap.getBoolean("deleted") == true) callback(Result.failure(IllegalArgumentException("삭제된 스터디입니다.")))
                else if (!snap.exists()) callback(Result.failure(IllegalArgumentException("코드를 확인해주세요. 예전 스터디라면 방장이 코드 보기를 다시 열어주세요.")))
                else callback(Result.success(Study(snap.id, snap.getString("name") ?: "스터디", "", "")))
            }.addOnFailureListener { callback(Result.failure(it)) }
    }

    // 기존 스터디도 방장이 코드를 공유할 때 이름 확인용 문서를 만들 수 있다.
    fun prepareInvite(study: Study, callback: (Result<Unit>) -> Unit) {
        db.collection("studyPreviews").document(study.id).set(mapOf("name" to study.name))
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun joinStudy(code: String, callback: (Result<Study>) -> Unit) {
        val user = uid
        if (user.isBlank()) return callback(Result.failure(IllegalStateException("로그인이 필요합니다.")))
        val ref = study(code.trim())
        val member = ref.collection("members").document(user)
        val membership = db.collection("users").document(user).collection("memberships").document(ref.id)
        val displayName = auth.currentUser?.email?.substringBefore('@') ?: "구성원"
        db.runTransaction { transaction ->
            val preview = transaction.get(db.collection("studyPreviews").document(ref.id))
            val memberSnap = transaction.get(member)
            if (preview.getBoolean("deleted") == true) throw IllegalArgumentException("삭제된 스터디입니다.")
            if (!preview.exists()) throw IllegalArgumentException("해당 초대 코드를 찾을 수 없습니다.")
            if (!memberSnap.exists()) {
                transaction.set(member, mapOf(
                    "uid" to user, "name" to displayName, "joinedAt" to FieldValue.serverTimestamp(),
                ))
                transaction.set(membership, mapOf(
                    "studyId" to ref.id, "joinedAt" to FieldValue.serverTimestamp(),
                ))
            }
        }.addOnSuccessListener {
            ref.get(Source.SERVER).addOnSuccessListener { callback(Result.success(it.toStudy())) }
                .addOnFailureListener { callback(Result.failure(it)) }
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun myStudies(deletedOnly: Boolean = false, callback: (Result<List<Study>>) -> Unit) {
        val user = uid
        db.collection("users").document(user).collection("memberships").get()
            .addOnSuccessListener { memberships ->
                if (memberships.isEmpty) return@addOnSuccessListener callback(Result.success(emptyList()))
                val result = mutableListOf<Study>()
                var remaining = memberships.size()
                var firstError: Exception? = null
                memberships.documents.forEach { item ->
                    study(item.id).get().addOnSuccessListener { snap ->
                        if (snap.exists()) {
                            val itemStudy = snap.toStudy()
                            if ((!deletedOnly && !itemStudy.deleted) ||
                                (deletedOnly && itemStudy.deleted && itemStudy.ownerId == user)) result.add(itemStudy)
                        }
                        remaining--
                        if (remaining == 0) finishList(firstError, result.sortedBy { it.name }, callback)
                    }.addOnFailureListener {
                        if (firstError == null) firstError = it
                        remaining--
                        if (remaining == 0) finishList(firstError, result, callback)
                    }
                }
            }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun setStudyDeleted(item: Study, deleted: Boolean, callback: (Result<Unit>) -> Unit) {
        val batch = db.batch()
        batch.update(study(item.id), "deleted", deleted)
        batch.set(db.collection("studyPreviews").document(item.id), mapOf("name" to item.name, "deleted" to deleted))
        batch.commit().addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun members(studyId: String, callback: (Result<List<Member>>) -> Unit) {
        study(studyId).collection("members").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { Member(it.id, it.getString("name") ?: it.id) }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveNotice(studyId: String, notice: String, callback: (Result<Unit>) -> Unit) {
        study(studyId).update("notice", notice)
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun weeks(studyId: String, callback: (Result<List<StudyWeek>>) -> Unit) {
        study(studyId).collection("weeks").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toWeek() }.sortedByDescending { it.number }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveWeek(studyId: String, currentId: String?, number: Int, goal: String, scope: String,
                 startAt: Long, endAt: Long,
                 callback: (Result<Unit>) -> Unit) {
        weeks(studyId) { result ->
            result.onSuccess { list ->
                val overlap = list.any { it.id != currentId &&
                    (it.number == number || (it.startAt > 0 && startAt < it.endAt && endAt > it.startAt)) }
                if (overlap) {
                    callback(Result.failure(IllegalArgumentException("주차 번호 또는 기간이 다른 주차와 겹칩니다.")))
                    return@onSuccess
                }
                val ref = currentId?.let { study(studyId).collection("weeks").document(it) }
                    ?: study(studyId).collection("weeks").document()
                ref.set(mapOf("number" to number, "goal" to goal, "scope" to scope,
                    "startAt" to startAt, "endAt" to endAt, "updatedAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { callback(Result.success(Unit)) }
                    .addOnFailureListener { callback(Result.failure(it)) }
            }.onFailure { callback(Result.failure(it)) }
        }
    }

    fun tasks(studyId: String, callback: (Result<List<StudyTask>>) -> Unit) {
        study(studyId).collection("tasks").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toTask() }.sortedBy { it.dueAt }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveTask(studyId: String, currentId: String?, weekId: String, title: String,
                 assignee: Member, dueAt: Long, role: String, callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("tasks").document(it) }
            ?: study(studyId).collection("tasks").document()
        val values = mutableMapOf<String, Any>(
            "weekId" to weekId, "title" to title, "assigneeId" to assignee.uid,
            "assigneeName" to assignee.name, "dueAt" to dueAt, "role" to role,
        )
        if (currentId == null) values["done"] = false
        ref.set(values, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun setTaskDone(studyId: String, taskId: String, done: Boolean, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("tasks").document(taskId).update(
            mapOf("done" to done, "completedAt" to if (done) FieldValue.serverTimestamp() else null)
        ).addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun deleteTask(studyId: String, taskId: String, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("tasks").document(taskId).delete()
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun personalEvents(callback: (Result<List<PersonalEvent>>) -> Unit) {
        db.collection("users").document(uid).get().addOnSuccessListener { doc ->
            val events = (doc.get("personalEvents") as? List<*>)?.mapNotNull { item ->
                val data = item as? Map<*, *> ?: return@mapNotNull null
                val title = data["title"] as? String ?: return@mapNotNull null
                val startsAt = data["startsAt"] as? Long ?: return@mapNotNull null
                PersonalEvent(title, startsAt)
            } ?: emptyList()
            callback(Result.success(events.sortedBy { it.startsAt }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun addPersonalEvent(title: String, startsAt: Long, callback: (Result<Unit>) -> Unit) {
        db.collection("users").document(uid).update("personalEvents",
            FieldValue.arrayUnion(mapOf("title" to title, "startsAt" to startsAt)))
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun meetings(studyId: String, callback: (Result<List<Meeting>>) -> Unit) {
        study(studyId).collection("meetings").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toMeeting() }.sortedBy { it.startsAt }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveMeeting(studyId: String, currentId: String?, title: String, startsAt: Long,
                    endsAt: Long, place: String, weekId: String, callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("meetings").document(it) }
            ?: study(studyId).collection("meetings").document()
        ref.set(mapOf("title" to title, "startsAt" to startsAt, "endsAt" to endsAt,
            "place" to place, "weekId" to weekId, "cancelled" to false))
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun cancelMeeting(studyId: String, meetingId: String, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("meetings").document(meetingId).update("cancelled", true)
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun materials(studyId: String, callback: (Result<List<MaterialLink>>) -> Unit) {
        study(studyId).collection("materials").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toMaterial() }.sortedBy { it.title }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveMaterial(studyId: String, currentId: String?, weekId: String, weekNumber: Int, title: String,
                     url: String, callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("materials").document(it) }
            ?: study(studyId).collection("materials").document()
        val values = mutableMapOf<String, Any>("weekId" to weekId, "weekNumber" to weekNumber,
            "title" to title, "url" to url)
        if (currentId == null) {
            values["authorId"] = uid
            values["authorName"] = auth.currentUser?.email?.substringBefore('@') ?: "구성원"
            values["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(values, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun deleteMaterial(studyId: String, materialId: String, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("materials").document(materialId).delete()
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun availability(studyId: String, callback: (Result<List<Availability>>) -> Unit) {
        study(studyId).collection("availability").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { d ->
                val slots = (d.get("slots") as? List<*>)?.mapNotNull { item ->
                    val m = item as? Map<*, *> ?: return@mapNotNull null
                    val start = m["start"] as? Long ?: return@mapNotNull null
                    val end = m["end"] as? Long ?: return@mapNotNull null
                    TimeCandidate(start, end)
                } ?: emptyList()
                Availability(d.id, d.getString("title") ?: "", d.getString("weekId") ?: "",
                    slots, d.getString("meetingId") ?: "", d.getString("place") ?: "")
            }.sortedBy { it.slots.firstOrNull()?.start ?: 0L }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun createAvailability(studyId: String, title: String, weekId: String, slots: List<TimeCandidate>, place: String,
                           callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("availability").document().set(mapOf(
            "title" to title, "weekId" to weekId, "meetingId" to "", "place" to place,
            "slots" to slots.map { mapOf("start" to it.start, "end" to it.end) },
        )).addOnSuccessListener { callback(Result.success(Unit)) }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun setAvailabilityPlace(studyId: String, roundId: String, place: String, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("availability").document(roundId).update("place", place)
            .addOnSuccessListener { callback(Result.success(Unit)) }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun responses(studyId: String, roundId: String, callback: (Result<Map<String, List<String>>>) -> Unit) {
        study(studyId).collection("availability").document(roundId).collection("responses").get()
            .addOnSuccessListener { snap -> callback(Result.success(snap.documents.associate { d ->
                d.id to ((d.get("states") as? List<*>)?.map { it as? String ?: "UNANSWERED" } ?: emptyList())
            })) }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveResponse(studyId: String, roundId: String, states: List<String>, callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("availability").document(roundId).collection("responses").document(uid)
            .set(mapOf("states" to states)).addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun confirmAvailability(studyId: String, round: Availability, index: Int,
                            callback: (Result<Unit>) -> Unit) {
        val roundRef = study(studyId).collection("availability").document(round.id)
        val meeting = study(studyId).collection("meetings").document()
        db.runTransaction { tx ->
            val snap = tx.get(roundRef)
            check(snap.getString("meetingId").isNullOrEmpty()) { "이미 확정된 모임입니다. 다시 조회해주세요." }
            val place = snap.getString("place").orEmpty()
            check(place.isNotBlank()) { "먼저 모임 장소를 설정해주세요." }
            val slot = round.slots[index]
            tx.set(meeting, mapOf("title" to round.title, "weekId" to round.weekId,
                "startsAt" to slot.start, "endsAt" to slot.end, "place" to place, "cancelled" to false))
            tx.update(roundRef, "meetingId", meeting.id)
        }.addOnSuccessListener { callback(Result.success(Unit)) }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun attendance(studyId: String, meetingId: String, callback: (Result<Map<String, String>>) -> Unit) {
        study(studyId).collection("meetings").document(meetingId).collection("attendance").get()
            .addOnSuccessListener { snap -> callback(Result.success(snap.documents.associate {
                it.id to (it.getString("status") ?: "UNRECORDED")
            })) }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveAttendance(studyId: String, meetingId: String, memberId: String, status: String,
                       callback: (Result<Unit>) -> Unit) {
        study(studyId).collection("meetings").document(meetingId).collection("attendance").document(memberId)
            .set(mapOf("status" to status)).addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun participation(studyId: String, weekId: String?, callback: (Result<List<Participation>>) -> Unit) {
        val ref = study(studyId)
        val loads = listOf("members", "tasks", "materials", "meetings").map { ref.collection(it).get() }
        Tasks.whenAllSuccess<QuerySnapshot>(loads).addOnSuccessListener { data ->
            val people = data[0].documents.map { Member(it.id, it.getString("name") ?: it.id) }
            val tasks = data[1].documents.map { it.toTask() }.filter { weekId == null || it.weekId == weekId }
            val materials = data[2].documents.map { it.toMaterial() }.filter { weekId == null || it.weekId == weekId }
            val meetings = data[3].documents.map { it.toMeeting() }.filter { !it.cancelled && (weekId == null || it.weekId == weekId) }
            fun finish(records: List<QuerySnapshot>) {
                callback(Result.success(people.map { person ->
                    summarizeParticipation(person, tasks, materials, records.map { snap ->
                        snap.documents.firstOrNull { it.id == person.uid }?.getString("status")
                    })
                }))
            }
            if (meetings.isEmpty()) finish(emptyList())
            else Tasks.whenAllSuccess<QuerySnapshot>(meetings.map {
                ref.collection("meetings").document(it.id).collection("attendance").get()
            }).addOnSuccessListener { finish(it) }.addOnFailureListener { callback(Result.failure(it)) }
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    private fun DocumentSnapshot.toStudy() = Study(id, getString("name") ?: "스터디",
        getString("goal") ?: "", getString("ownerId") ?: "", getString("notice") ?: "", getBoolean("deleted") ?: false)
    private fun DocumentSnapshot.toWeek() = StudyWeek(id, getLong("number")?.toInt() ?: 0,
        getString("goal") ?: "", getString("scope") ?: "", getLong("startAt") ?: 0L, getLong("endAt") ?: 0L)
    private fun DocumentSnapshot.toTask() = StudyTask(id, getString("weekId") ?: "",
        getString("title") ?: "", getString("assigneeId") ?: "", getString("assigneeName") ?: "",
        getLong("dueAt") ?: 0L, getBoolean("done") ?: false, getString("role") ?: "")
    private fun DocumentSnapshot.toMeeting() = Meeting(id, getString("title") ?: "",
        getLong("startsAt") ?: 0L, getLong("endsAt") ?: 0L,
        getString("place") ?: "", getBoolean("cancelled") ?: false, getString("weekId") ?: "")
    private fun DocumentSnapshot.toMaterial() = MaterialLink(id, getString("weekId") ?: "",
        getLong("weekNumber")?.toInt() ?: 0,
        getString("title") ?: "", getString("url") ?: "", getString("authorId") ?: "",
        getString("authorName") ?: "등록자", getTimestamp("createdAt")?.toDate()?.time ?: 0L)

    private fun <T> finishList(error: Exception?, value: T, callback: (Result<T>) -> Unit) {
        callback(if (error == null) Result.success(value) else Result.failure(error))
    }
}

// 출석 미기록은 결석 수에 포함하지 않는다.
internal fun summarizeParticipation(member: Member, tasks: List<StudyTask>, materials: List<MaterialLink>,
                                    statuses: List<String?>): Participation {
    val assigned = tasks.filter { it.assigneeId == member.uid }
    return Participation(member, statuses.count { it == "PRESENT" }, statuses.count { it == "LATE" },
        statuses.count { it == "ABSENT" }, statuses.count { it == null || it == "UNRECORDED" },
        assigned.count { it.done }, assigned.size, materials.count { it.authorId == member.uid })
}
