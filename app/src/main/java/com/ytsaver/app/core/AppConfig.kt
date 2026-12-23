package com.ytsaver.app.core

import com.ytsaver.app.BuildConfig

/**
 * Central application constants injected from gradle.properties / BuildConfig
 * so the app name and GitHub release coordinates can be changed in one place.
 */
object AppConfig {
    const val APP_NAME: String = BuildConfig.APP_NAME
    const val GITHUB_OWNER: String = BuildConfig.GITHUB_OWNER
    const val GITHUB_REPO: String = BuildConfig.GITHUB_REPO
    const val VERSION_NAME: String = BuildConfig.VERSION_NAME
    const val VERSION_CODE: Int = BuildConfig.VERSION_CODE

    val githubRepoUrl: String
        get() = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"

    val githubLatestReleaseApiUrl: String
        get() = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
}
