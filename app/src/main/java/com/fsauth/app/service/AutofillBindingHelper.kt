package com.fsauth.app.service

import com.fsauth.app.data.repository.DomainMatcher
import com.fsauth.app.domain.model.VaultItem

/**
 * Pure-Kotlin helpers for determining whether a credential is already bound to a target
 * website/app and ranking likely-matching unbound credentials during first-use Autofill picking.
 */
object AutofillBindingHelper {

    data class TargetDescriptor(
        val isWeb: Boolean,
        val rawValue: String,
        val displayLabel: String
    )

    /**
     * Canonical normalized target key used to match a login fill with an immediate follow-up
     * 2FA OTP field on the same website (registrable eTLD+1 domain) or Android app (packageName).
     */
    fun canonicalTargetKey(packageName: String?, webDomain: String?): String? {
        val cleanDomain = webDomain?.trim().orEmpty()
        if (cleanDomain.isNotEmpty()) {
            val reg = DomainMatcher.extractRegistrableDomain(cleanDomain).ifBlank { cleanDomain.lowercase() }
            return "web:$reg"
        }
        val cleanPkg = packageName?.trim()?.lowercase().orEmpty()
        if (cleanPkg.isNotEmpty()) {
            return "app:$cleanPkg"
        }
        return null
    }

    fun describeTarget(
        packageName: String?,
        webDomain: String?,
        resolvedAppLabel: String? = null
    ): TargetDescriptor? {
        val cleanDomain = webDomain?.trim().orEmpty()
        if (cleanDomain.isNotEmpty()) {
            val host = DomainMatcher.extractHost(cleanDomain).ifBlank { cleanDomain }
            return TargetDescriptor(
                isWeb = true,
                rawValue = host,
                displayLabel = host
            )
        }
        val cleanPkg = packageName?.trim().orEmpty()
        if (cleanPkg.isNotEmpty()) {
            val appName = resolvedAppLabel?.trim().orEmpty()
            val label = if (appName.isNotEmpty() && !appName.equals(cleanPkg, ignoreCase = true)) {
                "$appName ($cleanPkg)"
            } else {
                cleanPkg
            }
            return TargetDescriptor(
                isWeb = false,
                rawValue = cleanPkg,
                displayLabel = label
            )
        }
        return null
    }

    /**
     * Returns true if [item] is already bound to the given target website (by eTLD+1)
     * or native Android app (by exact packageName).
     */
    fun isBoundToTarget(
        item: VaultItem,
        packageName: String?,
        webDomain: String?
    ): Boolean {
        val cleanDomain = webDomain?.trim().orEmpty()
        if (cleanDomain.isNotEmpty()) {
            return item.url.isNotBlank() && DomainMatcher.domainsMatch(item.url, cleanDomain)
        }
        val cleanPkg = packageName?.trim().orEmpty()
        if (cleanPkg.isNotEmpty()) {
            return item.packageName.equals(cleanPkg, ignoreCase = true)
        }
        return true
    }

    /**
     * Returns the item's existing binding string for the same target slot (web URL or Android package)
     * if it already holds a different target, or null if currently unbound in that slot.
     */
    fun existingDifferentBinding(
        item: VaultItem,
        packageName: String?,
        webDomain: String?
    ): String? {
        val cleanDomain = webDomain?.trim().orEmpty()
        if (cleanDomain.isNotEmpty()) {
            val existingHost = DomainMatcher.extractHost(item.url)
            if (existingHost.isNotEmpty() && !DomainMatcher.domainsMatch(item.url, cleanDomain)) {
                return existingHost
            }
            return null
        }
        val cleanPkg = packageName?.trim().orEmpty()
        if (cleanPkg.isNotEmpty()) {
            val existingPkg = item.packageName.trim()
            if (existingPkg.isNotEmpty() && !existingPkg.equals(cleanPkg, ignoreCase = true)) {
                return existingPkg
            }
        }
        return null
    }

    /**
     * Computes a friendly default title for a newly saved credential based on brand catalog,
     * Android app label, or registrable web domain.
     */
    fun suggestCredentialTitle(
        packageName: String?,
        webDomain: String?,
        resolvedAppLabel: String? = null
    ): String {
        val cleanDomain = webDomain?.trim().orEmpty()
        if (cleanDomain.isNotEmpty()) {
            val reg = DomainMatcher.extractRegistrableDomain(cleanDomain)
            val stem = reg.substringBefore('.').trim()
            if (stem.isNotEmpty()) {
                return stem.replaceFirstChar { it.uppercase() }
            }
            return cleanDomain
        }
        val appLabel = resolvedAppLabel?.trim().orEmpty()
        if (appLabel.isNotEmpty()) return appLabel
        val cleanPkg = packageName?.trim().orEmpty()
        val tail = cleanPkg.substringAfterLast('.').trim()
        if (tail.isNotEmpty() && !tail.equals("android", true) && !tail.equals("app", true) && !tail.equals("main", true)) {
            return tail.replaceFirstChar { it.uppercase() }
        }
        return cleanPkg.ifEmpty { "自动保存账号" }
    }

    /**
     * Ranks LOGIN items for the Autofill Picker:
     * 1) Already bound to target (highest priority)
     * 2) Unbound items whose brandKey / title / domain likely matches the target
     * 3) Remaining items (starred first, then recently used)
     */
    fun rankForPicker(
        items: List<VaultItem>,
        packageName: String?,
        webDomain: String?,
        resolvedAppLabel: String? = null
    ): List<VaultItem> {
        val inferredTargetBrand = DomainMatcher.inferBrandKey(
            title = resolvedAppLabel.orEmpty(),
            url = webDomain.orEmpty(),
            packageName = packageName.orEmpty()
        )
        val domainStem = DomainMatcher.extractRegistrableDomain(webDomain.orEmpty())
            .substringBefore('.').lowercase()
        val appNameLower = resolvedAppLabel?.trim()?.lowercase().orEmpty()

        fun relevanceScore(item: VaultItem): Int {
            if (isBoundToTarget(item, packageName, webDomain)) return 300
            val itemBrand = item.brandKey.ifBlank {
                DomainMatcher.inferBrandKey(item.title, item.url, item.packageName, item.type)
            }
            if (inferredTargetBrand.isNotEmpty() && itemBrand == inferredTargetBrand) return 200
            val titleLower = item.title.lowercase()
            if (domainStem.length >= 3 && titleLower.contains(domainStem)) return 160
            if (appNameLower.length >= 2 && (titleLower.contains(appNameLower) || appNameLower.contains(titleLower))) {
                return 150
            }
            return if (item.starred) 20 else 0
        }

        return items.sortedWith(
            compareByDescending<VaultItem> { relevanceScore(it) }
                .thenByDescending { it.starred }
                .thenBy { it.title.lowercase() }
        )
    }
}
