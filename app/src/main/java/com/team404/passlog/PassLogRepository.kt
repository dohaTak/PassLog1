package com.team404.passlog

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

data class Study(val id: String, val name: String, val goal: String, val ownerId: String, val notice: String = "")
data class StudyWeek(val id: String, val number: Int, val goal: String, val scope: String)
data class StudyTask(
    val id: String, val weekId: String, val title: String, val assigneeId: String,
    val assigneeName: String, val dueAt: Long, val done: Boolean,
)
data class Meeting(
    val id: String, val title: String, val startsAt: Long, val endsAt: Long,
    val place: String, val cancelled: Boolean,
)
data class MaterialLink(
    val id: String, val weekId: String, val weekNumber: Int, val title: String, val url: String,
    val authorId: String,
)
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
        batch.set(ref.collection("members").document(owner), mapOf(
            "uid" to owner, "name" to displayName, "joinedAt" to FieldValue.serverTimestamp(),
        ))
        batch.set(db.collection("users").document(owner).collection("memberships").document(ref.id), mapOf(
            "studyId" to ref.id, "joinedAt" to FieldValue.serverTimestamp(),
        ))
        batch.commit().addOnSuccessListener { callback(Result.success(Study(ref.id, name, goal, owner))) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun previewStudy(code: String, callback: (Result<Study>) -> Unit) {
        study(code.trim()).get().addOnSuccessListener { snap ->
            if (!snap.exists()) callback(Result.failure(IllegalArgumentException("해당 초대 코드를 찾을 수 없습니다.")))
            else callback(Result.success(snap.toStudy()))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun joinStudy(code: String, callback: (Result<Study>) -> Unit) {
        val user = uid
        if (user.isBlank()) return callback(Result.failure(IllegalStateException("로그인이 필요합니다.")))
        val ref = study(code.trim())
        val member = ref.collection("members").document(user)
        val membership = db.collection("users").document(user).collection("memberships").document(ref.id)
        val displayName = auth.currentUser?.email?.substringBefore('@') ?: "구성원"
        db.runTransaction { transaction ->
            val studySnap = transaction.get(ref)
            val memberSnap = transaction.get(member)
            if (!studySnap.exists()) throw IllegalArgumentException("해당 초대 코드를 찾을 수 없습니다.")
            if (memberSnap.exists()) throw IllegalStateException("이미 참여한 스터디입니다.")
            transaction.set(member, mapOf(
                "uid" to user, "name" to displayName, "joinedAt" to FieldValue.serverTimestamp(),
            ))
            transaction.set(membership, mapOf(
                "studyId" to ref.id, "joinedAt" to FieldValue.serverTimestamp(),
            ))
            studySnap.toStudy()
        }.addOnSuccessListener { callback(Result.success(it)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun myStudies(callback: (Result<List<Study>>) -> Unit) {
        val user = uid
        db.collection("users").document(user).collection("memberships").get()
            .addOnSuccessListener { memberships ->
                if (memberships.isEmpty) return@addOnSuccessListener callback(Result.success(emptyList()))
                val result = mutableListOf<Study>()
                var remaining = memberships.size()
                var firstError: Exception? = null
                memberships.documents.forEach { item ->
                    study(item.id).get().addOnSuccessListener { snap ->
                        if (snap.exists()) result.add(snap.toStudy())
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
                 callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("weeks").document(it) }
            ?: study(studyId).collection("weeks").document()
        ref.set(mapOf("number" to number, "goal" to goal, "scope" to scope, "updatedAt" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun tasks(studyId: String, callback: (Result<List<StudyTask>>) -> Unit) {
        study(studyId).collection("tasks").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toTask() }.sortedBy { it.dueAt }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveTask(studyId: String, currentId: String?, weekId: String, title: String,
                 assignee: Member, dueAt: Long, callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("tasks").document(it) }
            ?: study(studyId).collection("tasks").document()
        val values = mutableMapOf<String, Any>(
            "weekId" to weekId, "title" to title, "assigneeId" to assignee.uid,
            "assigneeName" to assignee.name, "dueAt" to dueAt,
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

    fun meetings(studyId: String, callback: (Result<List<Meeting>>) -> Unit) {
        study(studyId).collection("meetings").get().addOnSuccessListener { result ->
            callback(Result.success(result.documents.map { it.toMeeting() }.sortedBy { it.startsAt }))
        }.addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveMeeting(studyId: String, currentId: String?, title: String, startsAt: Long,
                    endsAt: Long, place: String, callback: (Result<Unit>) -> Unit) {
        val ref = currentId?.let { study(studyId).collection("meetings").document(it) }
            ?: study(studyId).collection("meetings").document()
        ref.set(mapOf("title" to title, "startsAt" to startsAt, "endsAt" to endsAt,
            "place" to place, "cancelled" to false))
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
            values["createdAt"] = FieldValue.serverTimestamp()
        }
        ref.set(values, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

        fun deleteMaterial(
        studyId: String,
        materialId: String,
        callback: (Result<Unit>) -> Unit
    ) {
        study(studyId).collection("materials").document(materialId)
            .delete()
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { callback(Result.failure(it)) }
    }
        
    private fun DocumentSnapshot.toStudy() = Study(id, getString("name") ?: "스터디",
        getString("goal") ?: "", getString("ownerId") ?: "", getString("notice") ?: "")
    private fun DocumentSnapshot.toWeek() = StudyWeek(id, getLong("number")?.toInt() ?: 0,
        getString("goal") ?: "", getString("scope") ?: "")
    private fun DocumentSnapshot.toTask() = StudyTask(id, getString("weekId") ?: "",
        getString("title") ?: "", getString("assigneeId") ?: "", getString("assigneeName") ?: "",
        getLong("dueAt") ?: 0L, getBoolean("done") ?: false)
    private fun DocumentSnapshot.toMeeting() = Meeting(id, getString("title") ?: "",
        getLong("startsAt") ?: 0L, getLong("endsAt") ?: 0L,
        getString("place") ?: "", getBoolean("cancelled") ?: false)
    private fun DocumentSnapshot.toMaterial() = MaterialLink(id, getString("weekId") ?: "",
        getLong("weekNumber")?.toInt() ?: 0,
        getString("title") ?: "", getString("url") ?: "", getString("authorId") ?: "")

    private fun <T> finishList(error: Exception?, value: T, callback: (Result<T>) -> Unit) {
        callback(if (error == null) Result.success(value) else Result.failure(error))
    }
}
