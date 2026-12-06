package com.techullurgy.codehorn.problem_submission.data

import com.techullurgy.codehorn.problem_submission.domain.Submission
import org.springframework.stereotype.Repository
import java.util.concurrent.ConcurrentHashMap

interface SubmissionRepository {
    fun save(submission: Submission): Submission
    fun findById(id: String): Submission?
    fun findByUser(userId: String, problemSlug: String? = null): List<Submission>
}

@Repository
class InMemorySubmissionRepository : SubmissionRepository {
    private val submissions = ConcurrentHashMap<String, Submission>()

    override fun save(submission: Submission): Submission {
        submissions[submission.id] = submission
        return submission
    }

    override fun findById(id: String): Submission? = submissions[id]

    override fun findByUser(userId: String, problemSlug: String?): List<Submission> =
        submissions.values
            .filter { it.userId == userId && (problemSlug == null || it.problemSlug == problemSlug) }
            .sortedByDescending { it.submittedAt }
}
