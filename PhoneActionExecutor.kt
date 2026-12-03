package com.example.data.system

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.util.Log
import com.example.data.model.ActionExecutionResult
import com.example.data.model.PhoneAction

private const val TAG = "PhoneActionExecutor"

data class ParsedAssistantReply(
    val displayText: String,
    val actions: List<PhoneAction>
)

class PhoneActionExecutor(private val context: Context) {

    fun parseReplyAndActions(rawReply: String): ParsedAssistantReply {
        val pattern = Regex("""\[\[ACTION:([A-Z_]+)(?:\|([^\]]*))?]]""")
        val actions = mutableListOf<PhoneAction>()

        for (match in pattern.findAll(rawReply)) {
            val type = match.groupValues[1]
            val paramsRaw = match.groupValues.getOrElse(2) { "" }
            val params = buildMap {
                paramsRaw.split("|").forEach { entry ->
                    val eq = entry.indexOf('=')
                    if (eq > 0) {
                        put(
                            entry.substring(0, eq).trim().lowercase(),
                            entry.substring(eq + 1).trim()
                        )
                    }
                }
            }

            val parsed: PhoneAction? = when (type) {
                "SET_ALARM" -> PhoneAction.SetAlarm(
                    hour = params["hour"]?.toIntOrNull()?.coerceIn(0, 23) ?: 7,
                    minute = params["minute"]?.toIntOrNull()?.coerceIn(0, 59) ?: 0,
                    label = params["label"]?.ifBlank { "Assistant Alarm" } ?: "Assistant Alarm"
                )
                "SET_TIMER" -> PhoneAction.SetTimer(
                    seconds = params["seconds"]?.toIntOrNull()?.coerceAtLeast(1) ?: 300,
                    label = params["label"]?.ifBlank { "Assistant Timer" } ?: "Assistant Timer"
                )
                "TOGGLE_FLASHLIGHT" -> {
                    val state = params["state"]?.lowercase() ?: "on"
                    PhoneAction.ToggleFlashlight(turnOn = state != "off" && state != "false")
                }
                "DIAL" -> params["number"]?.takeIf { it.isNotBlank() }?.let { PhoneAction.DialNumber(it) }
                "SEND_SMS" -> PhoneAction.SendSms(
                    to = params["to"].orEmpty(),
                    body = params["body"].orEmpty()
                )
                "OPEN_SETTINGS" -> PhoneAction.OpenSettings(
                    section = params["section"]?.ifBlank { "main" } ?: "main"
                )
                "WEB_SEARCH" -> params["query"]?.takeIf { it.isNotBlank() }?.let { PhoneAction.WebSearch(it) }
                "OPEN_URL" -> params["url"]?.takeIf { it.isNotBlank() }?.let { PhoneAction.OpenUrl(it) }
                "SAVE_NOTE" -> {
                    val content = params["content"].orEmpty()
                    if (content.isNotBlank()) {
                        PhoneAction.SaveNote(
                            title = params["title"]?.ifBlank { "Quick Note" } ?: "Quick Note",
                            content = content
                        )
                    } else null
                }
                "OPEN_VISION" -> PhoneAction.OpenVision
                else -> null
            }
            if (parsed != null) actions.add(parsed)
        }

        val cleanText = rawReply.replace(pattern, "").trim()
        return ParsedAssistantReply(displayText = cleanText, actions = actions)
    }

    fun execute(action: PhoneAction): ActionExecutionResult {
        return when (action) {
            is PhoneAction.SetAlarm -> startSafeIntent(
                action = action,
                intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, action.hour)
                    putExtra(AlarmClock.EXTRA_MINUTES, action.minute)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                },
                okText = "Prepared alarm for %02d:%02d (%s)".format(action.hour, action.minute, action.label),
                failText = "No Clock app found to set an alarm."
            )

            is PhoneAction.SetTimer -> startSafeIntent(
                action = action,
                intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, action.seconds)
                    putExtra(AlarmClock.EXTRA_MESSAGE, action.label)
                },
                okText = "Prepared timer for ${formatSeconds(action.seconds)} (${action.label})",
                failText = "No Clock app found to start a timer."
            )

            is PhoneAction.ToggleFlashlight -> toggleTorch(action)

            is PhoneAction.DialNumber -> {
                val dialDigits = action.number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                startSafeIntent(
                    action = action,
                    intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$dialDigits")),
                    okText = "Opened dialer for ${dialDigits.ifBlank { action.number }}",
                    failText = "No phone dialer available."
                )
            }

            is PhoneAction.SendSms -> {
                val phone = action.to.filter { it.isDigit() || it == '+' }
                startSafeIntent(
                    action = action,
                    intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                        putExtra("sms_body", action.body)
                    },
                    okText = "Opened SMS composer${if (phone.isNotBlank()) " for $phone" else ""}",
                    failText = "No messaging app available."
                )
            }

            is PhoneAction.OpenSettings -> {
                val target = when (action.section.lowercase()) {
                    "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
                    "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
                    "display" -> Settings.ACTION_DISPLAY_SETTINGS
                    "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
                    "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
                    "apps" -> Settings.ACTION_APPLICATION_SETTINGS
                    else -> Settings.ACTION_SETTINGS
                }
                startSafeIntent(
                    action = action,
                    intent = Intent(target),
                    okText = "Opened ${action.section} settings",
                    failText = "Could not open ${action.section} settings."
                )
            }

            is PhoneAction.WebSearch -> startSafeIntent(
                action = action,
                intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://duckduckgo.com/?q=${Uri.encode(action.query)}")
                ),
                okText = "Launched browser search for \"${action.query}\"",
                failText = "No browser found to open web search."
            )

            is PhoneAction.OpenUrl -> {
                val fixed = if (action.url.startsWith("http://") || action.url.startsWith("https://")) {
                    action.url
                } else {
                    "https://${action.url}"
                }
                startSafeIntent(
                    action = action,
                    intent = Intent(Intent.ACTION_VIEW, Uri.parse(fixed)),
                    okText = "Opened $fixed",
                    failText = "No browser found to open $fixed."
                )
            }

            is PhoneAction.SaveNote -> ActionExecutionResult(
                action = action,
                success = true,
                summary = "Saved note \"${action.title}\" to Personal Vault"
            )

            is PhoneAction.OpenVision -> ActionExecutionResult(
                action = action,
                success = true,
                summary = "Switched to live Camera Vision"
            )
        }
    }

    private fun toggleTorch(action: PhoneAction.ToggleFlashlight): ActionExecutionResult {
        return try {
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = manager.cameraIdList.firstOrNull { camId ->
                manager.getCameraCharacteristics(camId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            if (id != null) {
                manager.setTorchMode(id, action.turnOn)
                ActionExecutionResult(
                    action = action,
                    success = true,
                    summary = if (action.turnOn) "Flashlight turned ON" else "Flashlight turned OFF"
                )
            } else {
                ActionExecutionResult(
                    action = action,
                    success = false,
                    summary = "No camera flash detected on this device."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Torch error", e)
            ActionExecutionResult(
                action = action,
                success = false,
                summary = "Flashlight unavailable: ${e.localizedMessage ?: "error"}"
            )
        }
    }

    private fun startSafeIntent(
        action: PhoneAction,
        intent: Intent,
        okText: String,
        failText: String
    ): ActionExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            ActionExecutionResult(action = action, success = true, summary = okText)
        } catch (e: Exception) {
            Log.w(TAG, "Intent failed: ${action.label}", e)
            ActionExecutionResult(action = action, success = false, summary = failText)
        }
    }

    private fun formatSeconds(total: Int): String {
        val m = total / 60
        val s = total % 60
        return when {
            m > 0 && s > 0 -> "${m}m ${s}s"
            m > 0 -> "${m}m"
            else -> "${s}s"
        }
    }
}
