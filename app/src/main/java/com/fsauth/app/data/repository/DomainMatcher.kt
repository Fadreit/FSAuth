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
     * Infers one of the built-in offline brand avatar keys without making any network requests.
     */
    fun inferBrandKey(
        title: String,
        url: String = "",
        packageName: String = "",
        type: VaultItemType = VaultItemType.LOGIN
    ): String {
        if (type == VaultItemType.NOTE) return "note"
        val haystack = "$title $url $packageName".lowercase()
        return when {
            "github" in haystack -> "github"
            "alipay" in haystack || "支付宝" in haystack -> "alipay"
            "google" in haystack || "gmail" in haystack -> "google"
            "wechat" in haystack || "weixin" in haystack || "微信" in haystack || "com.tencent.mm" in haystack -> "wechat"
            "bilibili" in haystack || "bili" in haystack || "哔哩" in haystack -> "bilibili"
            "steam" in haystack -> "steam"
            "aws" in haystack || "amazon" in haystack -> "aws"
            "proton" in haystack -> "proton"
            "weibo" in haystack || "微博" in haystack -> "weibo"
            else -> title.trim().lowercase().take(24)
        }
    }
}
