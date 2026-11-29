package com.fsauth.app.service

import android.app.assist.AssistStructure
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId

data class ParsedAutofillStructure(
    val packageName: String?,
    val webDomain: String?,
    val usernameIds: List<AutofillId>,
    val passwordIds: List<AutofillId>,
    val extractedUsername: String,
    val extractedPassword: String
) {
    val hasFillableFields: Boolean
        get() = usernameIds.isNotEmpty() || passwordIds.isNotEmpty()

    val allTargetIds: List<AutofillId>
        get() = (usernameIds + passwordIds).distinct()
}

/**
 * Traverses Android [AssistStructure] nodes to locate username/email and password fields
 * plus the target app packageName or browser webDomain.
 */
object AutofillStructureParser {

    private val USERNAME_KEYWORDS = listOf("user", "email", "mail", "login", "account", "phone", "mobile", "账号", "手机", "邮箱")
    private val PASSWORD_KEYWORDS = listOf("pass", "pwd", "secret", "pin", "密码", "口令")

    fun parse(structure: AssistStructure, selfPackageName: String): ParsedAutofillStructure {
        val usernameIds = ArrayList<AutofillId>()
        val passwordIds = ArrayList<AutofillId>()
        var webDomain: String? = null
        var packageName: String? = structure.activityComponent?.packageName
        var extractedUsername = ""
        var extractedPassword = ""

        for (w in 0 until structure.windowNodeCount) {
            val root = structure.getWindowNodeAt(w).rootViewNode ?: continue
            traverse(root) { node ->
                if (webDomain == null && !node.webDomain.isNullOrBlank()) {
                    webDomain = node.webDomain
                }
                if (packageName.isNullOrBlank() && !node.idPackage.isNullOrBlank()) {
                    packageName = node.idPackage
                }
                val autofillId = node.autofillId ?: return@traverse

                val fieldKind = classifyNode(node)
                val currentText = node.autofillValue?.takeIf { it.isText }?.textValue?.toString()
                    ?: node.text?.toString()
                    ?: ""

                when (fieldKind) {
                    FieldKind.PASSWORD -> {
                        passwordIds.add(autofillId)
                        if (extractedPassword.isEmpty() && currentText.isNotEmpty()) {
                            extractedPassword = currentText
                        }
                    }
                    FieldKind.USERNAME -> {
                        usernameIds.add(autofillId)
                        if (extractedUsername.isEmpty() && currentText.isNotEmpty()) {
                            extractedUsername = currentText.trim()
                        }
                    }
                    FieldKind.NONE -> Unit
                }
            }
        }

        // Ignore filling our own app
        if (packageName == selfPackageName) {
            return ParsedAutofillStructure(
                packageName = packageName,
                webDomain = null,
                usernameIds = emptyList(),
                passwordIds = emptyList(),
                extractedUsername = "",
                extractedPassword = ""
            )
        }

        return ParsedAutofillStructure(
            packageName = packageName,
            webDomain = webDomain,
            usernameIds = usernameIds.distinct(),
            passwordIds = passwordIds.distinct(),
            extractedUsername = extractedUsername,
            extractedPassword = extractedPassword
        )
    }

    private fun traverse(node: AssistStructure.ViewNode, visitor: (AssistStructure.ViewNode) -> Unit) {
        visitor(node)
        for (i in 0 until node.childCount) {
            traverse(node.getChildAt(i), visitor)
        }
    }

    private enum class FieldKind { USERNAME, PASSWORD, NONE }

    private fun classifyNode(node: AssistStructure.ViewNode): FieldKind {
        if (node.autofillType != View.AUTOFILL_TYPE_TEXT) return FieldKind.NONE

        // 1. Explicit Android autofillHints
        val hints = node.autofillHints.orEmpty().map { it.lowercase() }
        if (hints.any { it.contains("password") }) return FieldKind.PASSWORD
        if (hints.any { it.contains("username") || it.contains("email") || it.contains("phone") }) {
            return FieldKind.USERNAME
        }

        // 2. HTML input metadata (browsers / WebViews)
        val htmlTag = node.htmlInfo?.tag?.lowercase()
        if (htmlTag == "input") {
            val attrs = node.htmlInfo?.attributes.orEmpty().associate {
                it.first.lowercase() to it.second.lowercase()
            }
            when (attrs["type"]) {
                "password" -> return FieldKind.PASSWORD
                "email", "tel" -> return FieldKind.USERNAME
            }
            val autocomplete = attrs["autocomplete"].orEmpty()
            if (autocomplete.contains("password")) return FieldKind.PASSWORD
            if (autocomplete.contains("username") || autocomplete.contains("email")) return FieldKind.USERNAME
        }

        // 3. InputType flags
        val inputType = node.inputType
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val isPasswordInput = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        if (isPasswordInput) return FieldKind.PASSWORD

        val isEmailInput = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
        if (isEmailInput) return FieldKind.USERNAME

        // 4. Heuristic fallback on idEntry / hint / contentDescription
        val idEntry = node.idEntry.orEmpty().lowercase()
        val hintText = node.hint.orEmpty().lowercase()
        val combined = "$idEntry $hintText"
        if (combined.isNotBlank()) {
            if (PASSWORD_KEYWORDS.any { it in combined }) return FieldKind.PASSWORD
            if (USERNAME_KEYWORDS.any { it in combined }) return FieldKind.USERNAME
        }

        return FieldKind.NONE
    }
}
