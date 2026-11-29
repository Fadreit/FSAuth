package com.fsauth.app.data.repository

import com.fsauth.app.domain.model.VaultItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandCatalogAndMatcherTest {

    @Test
    fun catalog_allKeysAreUniqueAndResolvable() {
        val keys = BrandCatalog.allSpecs.map { it.key }
        assertEquals("BrandCatalog contains duplicate keys", keys.size, keys.toSet().size)
        assertTrue("Expected at least 100 built-in brands", BrandCatalog.brands.size >= 100)
        assertTrue("Expected at least 10 general icons", BrandCatalog.generalIcons.size >= 10)

        for (spec in BrandCatalog.allSpecs) {
            assertNotNull("Failed to resolve key ${spec.key}", BrandCatalog.findByKey(spec.key))
        }

        // Legacy alias compatibility
        assertEquals("weibo", BrandCatalog.findByKey("sinaweibo")?.key)
        assertEquals("general_cloud", BrandCatalog.findByKey("aws")?.key)
    }

    @Test
    fun inferBrandKey_matchesPackageDomainSubdomainAndChineseAliases() {
        // Priority 1: Android packageName
        assertEquals("wechat", DomainMatcher.inferBrandKey("个人账号", packageName = "com.tencent.mm"))
        assertEquals("alipay", DomainMatcher.inferBrandKey("支付", packageName = "com.eg.android.AlipayGphone"))
        assertEquals("bilibili", DomainMatcher.inferBrandKey("视频", packageName = "tv.danmaku.bili"))
        assertEquals("general_shop", DomainMatcher.inferBrandKey("购物", packageName = "com.jingdong.app.mall"))

        // Priority 2: Exact subdomain beats registrable domain; bare registrable domain still works
        assertEquals("gmail", DomainMatcher.inferBrandKey("工作邮箱", url = "https://mail.google.com/mail/u/0/"))
        assertEquals("googledrive", DomainMatcher.inferBrandKey("云盘", url = "https://drive.google.com"))
        assertEquals("google", DomainMatcher.inferBrandKey("主账号", url = "https://accounts.google.com/signin"))
        assertEquals("google", DomainMatcher.inferBrandKey("地图", url = "https://maps.google.com"))
        assertEquals("wechat", DomainMatcher.inferBrandKey("公众号", url = "https://weixin.qq.com"))
        assertEquals("qq", DomainMatcher.inferBrandKey("腾讯账号", url = "https://im.qq.com"))
        assertEquals("github", DomainMatcher.inferBrandKey("代码托管", url = "https://gist.github.com"))

        // Priority 3: Title Chinese/English aliases
        assertEquals("xiaohongshu", DomainMatcher.inferBrandKey("小红书主号"))
        assertEquals("bilibili", DomainMatcher.inferBrandKey("我的B站账号"))
        assertEquals("chinarailway", DomainMatcher.inferBrandKey("铁路12306"))
        assertEquals("deepseek", DomainMatcher.inferBrandKey("DeepSeek API"))
        assertEquals("general_bank", DomainMatcher.inferBrandKey("招商银行"))
        assertEquals("qq", DomainMatcher.inferBrandKey("我的QQ"))

        // Secure Note defaults to "note"
        assertEquals("note", DomainMatcher.inferBrandKey("GitHub 恢复码", type = VaultItemType.NOTE))
    }

    @Test
    fun inferBrandKey_shortAsciiKeywordsDoNotFalseMatchInsideWords() {
        // Must NOT match "ins" (instagram), "ea" (EA), "cf" (cloudflare), or "x" (Twitter/X)
        assertEquals("", DomainMatcher.inferBrandKey("Install Guide"))
        assertEquals("", DomainMatcher.inferBrandKey("Example Portal"))
        assertEquals("", DomainMatcher.inferBrandKey("abcfoo service"))
        assertEquals("", DomainMatcher.inferBrandKey("Reading List"))
    }

    @Test
    fun fallbackPalette_isDeterministicAndInRange() {
        val c1 = BrandCatalog.fallbackColorFor("My Private NAS")
        val c2 = BrandCatalog.fallbackColorFor("my private nas")
        assertEquals(c1, c2)
        assertTrue(c1 in BrandCatalog.fallbackPaletteArgb)
    }
}
