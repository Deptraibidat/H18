package com.personal.gamelauncher.updater

data class ApkReleaseInfo(
    val versionCode: Long,
    val versionName: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val notes: String = ""
)

data class UpdateManifest(
    val pcruntime: ApkReleaseInfo? = null,
    val launcher: ApkReleaseInfo? = null
)

data class UpdatePlan(
    val pcruntimeUpdate: ApkReleaseInfo? = null,
    val launcherUpdate: ApkReleaseInfo? = null
) {
    val hasUpdates: Boolean get() = pcruntimeUpdate != null || launcherUpdate != null

    /** SPEC v1.1 Section 13.3 #6: Always update PCRuntime BEFORE GameLauncher. */
    fun orderedSteps(): List<Pair<String, ApkReleaseInfo>> {
        val list = ArrayList<Pair<String, ApkReleaseInfo>>(2)
        pcruntimeUpdate?.let { list.add("pcruntime" to it) }
        launcherUpdate?.let { list.add("launcher" to it) }
        return list
    }
}
