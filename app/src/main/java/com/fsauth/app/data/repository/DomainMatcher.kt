package com.fsauth.app.data.repository

import com.fsauth.app.domain.model.VaultItemType
import java.net.URI

/**
 * Pure-Kotlin offline domain normalization (eTLD+1 matching) and offline brand icon key inference.
 */
object DomainMatcher {

    private val TWO_LEVEL_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk",
        "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
        "com.hk", "com.tw", "co.jp", "ne.jp", "or.jp",
        "com.au", "com.sg", "com.br", "co.kr", "co.in"
    )

    fun extractHost(rawUrlOrDomain: String): String {
        val trimmed = rawUrlOrDomain.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        val host = runCatching { URI(withScheme).host }.getOrNull()
            ?: trimmed.substringAfter("://").substringBefore('/').substringBefore(':').substringBefore('?')
        return host.trim().trimStart('.').trimEnd('.').removePrefix("www.")
    }

    /**
     * Extracts registrable base domain (eTLD+1), e.g.:
     * "accounts.google.com" -> "google.com"
     * "login.taobao.com.cn" -> "taobao.com.cn"
     */
    fun extractRegistrableDomain(rawUrlOrDomain: String): String {
        val host = extractHost(rawUrlOrDomain)
        if (host.isEmpty()) return ""
        // IP address or localhost
        if (host == "localhost" || host.all { it.isDigit() || it == '.' }) return host

        val parts = host.split('.').filter { it.isNotEmpty() }
        if (parts.size <= 2) return host

        val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
        return if (lastTwo in TWO_LEVEL_PUBLIC_SUFFIXES && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun domainsMatch(urlOrDomainA: String, urlOrDomainB: String): Boolean {
        val a = extractRegistrableDomain(urlOrDomainA)
        val b = extractRegistrableDomain(urlOrDomainB)
        return a.isNotEmpty() && a == b
    }

    /**
     * Infers a built-in offline icon key from [BrandCatalog] without making any network requests.
     * Matching priority:
     * 1. Exact Android packageName match (brands first, then general icons)
     * 2. Exact host match, then registrable domain (eTLD+1) match (brands first, then general icons)
     * 3. Title keyword match with word-boundary protection for short ASCII tokens
     * Returns "" when unmatched so UI renders a deterministic soft-palette initial avatar.
     */
    fun inferBrandKey(
        title: String,
        url: String = "",
        packageName: String = "",
        type: VaultItemType = VaultItemType.LOGIN
    ): String {
        if (type == VaultItemType.NOTE) return "note"

        val normalizedPkg = packageName.trim().lowercase()
        val host = extractHost(url)
        val regDomain = extractRegistrableDomain(url)
        val normalizedTitle = title.trim().lowercase()

        // Priority 1: Android package name match
        if (normalizedPkg.isNotEmpty()) {
            findByPackage(BrandCatalog.brands, normalizedPkg)?.let { return it.key }
            findByPackage(BrandCatalog.generalIcons, normalizedPkg)?.let { return it.key }
        }

        // Priority 2: Exact host match (e.g. mail.google.com -> gmail), then eTLD+1 match
        if (host.isNotEmpty()) {
            findByExactHost(BrandCatalog.brands, host)?.let { return it.key }
            findByExactHost(BrandCatalog.generalIcons, host)?.let { return it.key }
        }
        if (regDomain.isNotEmpty()) {
            findByRegistrableDomain(BrandCatalog.brands, regDomain)?.let { return it.key }
            findByRegistrableDomain(BrandCatalog.generalIcons, regDomain)?.let { return it.key }
        }

        // Priority 3: Title keyword match (longest keyword wins; short ASCII tokens require boundaries)
        if (normalizedTitle.isNotEmpty()) {
            findByTitleKeyword(BrandCatalog.brands, normalizedTitle)?.let { return it.key }
            findByTitleKeyword(BrandCatalog.generalIcons, normalizedTitle)?.let { return it.key }
        }

        return ""
    }

    private fun findByPackage(specs: List<BrandSpec>, normalizedPkg: String): BrandSpec? {
        return specs.firstOrNull { spec ->
            spec.packages.any { it.equals(normalizedPkg, ignoreCase = true) }
        }
    }

    private fun findByExactHost(specs: List<BrandSpec>, host: String): BrandSpec? {
        var bestSpec: BrandSpec? = null
        var bestLen = 0
        for (spec in specs) {
            for (rawDomain in spec.domains) {
                val clean = rawDomain.lowercase()
                if ((host == clean || host.endsWith(".$clean")) && clean.length > bestLen) {
                    bestLen = clean.length
                    bestSpec = spec
                }
            }
        }
        return bestSpec
    }

    private fun findByRegistrableDomain(specs: List<BrandSpec>, regDomain: String): BrandSpec? {
        return specs.firstOrNull { spec ->
            spec.domains.any { domain ->
                val clean = domain.lowercase()
                clean == regDomain && extractRegistrableDomain(clean) == regDomain
            }
        }
    }

    private fun findByTitleKeyword(specs: List<BrandSpec>, normalizedTitle: String): BrandSpec? {
        var bestSpec: BrandSpec? = null
        var bestScore = 0
        for (spec in specs) {
            for (rawKw in spec.keywords) {
                val kw = rawKw.trim().lowercase()
                if (kw.isEmpty()) continue
                if (matchesKeyword(normalizedTitle, kw) && kw.length > bestScore) {
                    bestScore = kw.length
                    bestSpec = spec
                }
            }
        }
        return bestSpec
    }

    private fun matchesKeyword(haystack: String, keyword: String): Boolean {
        val isShortAscii = keyword.length <= 3 && keyword.all { it.code < 128 }
        if (!isShortAscii) {
            return haystack.contains(keyword)
        }
        var searchFrom = 0
        while (searchFrom <= haystack.length - keyword.length) {
            val idx = haystack.indexOf(keyword, searchFrom)
            if (idx < 0) return false
            val leftOk = idx == 0 || !isAsciiWordChar(haystack[idx - 1])
            val rightIndex = idx + keyword.length
            val rightOk = rightIndex >= haystack.length || !isAsciiWordChar(haystack[rightIndex])
            if (leftOk && rightOk) return true
            searchFrom = idx + 1
        }
        return false
    }

    private fun isAsciiWordChar(ch: Char): Boolean {
        return (ch in 'a'..'z') || (ch in 'A'..'Z') || (ch in '0'..'9')
    }
}
