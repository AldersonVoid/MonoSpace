package com.monospace.cloner.model

data class ClonedAppTile(
    val packageName: String,
    val label: String,
    val userId: Int,
    val cloneNumber: Int
)

data class HostAppItem(
    val packageName: String,
    val label: String,
    val versionName: String,
    val clonedCount: Int,
    val isSystemApp: Boolean
)
