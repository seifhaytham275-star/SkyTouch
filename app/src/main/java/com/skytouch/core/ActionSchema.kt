package com.skytouch.core

import kotlinx.serialization.Serializable

@Serializable
data class UiElement(
    val id: Int,
    val text: String = "",
    val contentDesc: String = "",
    val className: String = "",
    val bounds: String = "",
    val clickable: Boolean = false,
    val editable: Boolean = false,
    val scrollable: Boolean = false,
    val hintText: String = "",
    val viewId: String = "",
    val focused: Boolean = false
)

@Serializable
data class AgentAction(
    val action: String,
    val nodeId: Int? = null,
    val x: Int? = null,
    val y: Int? = null,
    val endX: Int? = null,
    val endY: Int? = null,
    val direction: String? = null,
    val text: String? = null,
    val appName: String? = null,
    val message: String = "",
    val needsConfirmation: Boolean = false,
    val reason: String = ""
)

@Serializable
enum class TaskStatus { IDLE, RUNNING, STOPPED, COMPLETED, ERROR }

@Serializable
data class AgentEvent(val status: TaskStatus, val message: String, val step: Int = 0)
