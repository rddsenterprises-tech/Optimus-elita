package com.example.data.model

sealed interface PhoneAction {
    val label: String

    data class SetAlarm(val hour: Int, val minute: Int, override val label: String) : PhoneAction
    data class SetTimer(val seconds: Int, override val label: String) : PhoneAction
    data class ToggleFlashlight(val turnOn: Boolean) : PhoneAction {
        override val label: String = if (turnOn) "Turn Flashlight On" else "Turn Flashlight Off"
    }
    data class DialNumber(val number: String) : PhoneAction {
        override val label: String = "Dial $number"
    }
    data class SendSms(val to: String, val body: String) : PhoneAction {
        override val label: String = "Message ${to.ifBlank { "Contact" }}"
    }
    data class OpenSettings(val section: String) : PhoneAction {
        override val label: String = "Open ${section.replaceFirstChar { it.uppercase() }} Settings"
    }
    data class WebSearch(val query: String) : PhoneAction {
        override val label: String = "Search: $query"
    }
    data class OpenUrl(val url: String) : PhoneAction {
        override val label: String = "Open Link"
    }
    data class SaveNote(val title: String, val content: String) : PhoneAction {
        override val label: String = "Saved Note: $title"
    }
    data object OpenVision : PhoneAction {
        override val label: String = "Open Live Camera Vision"
    }
}

data class ActionExecutionResult(
    val action: PhoneAction,
    val success: Boolean,
    val summary: String
)

data class WebSource(
    val title: String,
    val url: String,
    val snippet: String
)
