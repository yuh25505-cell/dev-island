package com.island.phone.system.backup

enum class ImportMode { OVERWRITE, MERGE }

enum class RejectReason {
    NOT_A_BACKUP,
    BROKEN_DATA,
    BACKUP_TOO_NEW,
    VERSION_MISMATCH_FOR_MERGE,
    READ_FAILED,
    HAS_PROBLEMS,
    SAFETY_BACKUP_FAILED,
}

sealed interface ImportResult {
    data object NeedRestart : ImportResult
    data object Merged : ImportResult
    data class Rejected(val reason: RejectReason) : ImportResult
}

// 导入前检查发现的问题种类
enum class ProblemKind {
    GRANT_UNKNOWN_APP,
    GRANT_MISSING_OWNER,
    VECTOR_MISMATCH,
}

data class BackupProblem(val kind: ProblemKind, val count: Int)

// 导入前检查的结果：这份备份里有多少记忆、预设、挂载，以及发现的问题
data class BackupPreview(
    val memories: Int,
    val presets: Int,
    val mounts: Int,
    val conflicts: Int,
    val problems: List<BackupProblem>,
) {
    val hasProblems: Boolean get() = problems.isNotEmpty()
}

sealed interface PreviewResult {
    data class Ready(val preview: BackupPreview) : PreviewResult
    data class Rejected(val reason: RejectReason) : PreviewResult
}
