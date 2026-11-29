package com.fsauth.app.data.repository

/**
 * Offline brand & general icon catalog metadata (100% pure Kotlin, JVM unit-testable).
 * Brand vector silhouettes are derived from Simple Icons (CC0 1.0) and bundled offline as
 * Android VectorDrawables under res/drawable/ic_brand_*.xml.
 */
enum class BrandCategory(val label: String) {
    DOMESTIC("国内"),
    INTERNATIONAL("国际"),
    DEVELOPER("开发与云"),
    FINANCE_GAME("金融与游戏"),
    GENERAL("通用")
}

data class BrandSpec(
    val key: String,
    val displayName: String,
    val category: BrandCategory,
    val colorArgb: Long,
    val domains: List<String> = emptyList(),
    val packages: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val isPopular: Boolean = false,
    val isGeneral: Boolean = false
)

object BrandCatalog {

    val brands: List<BrandSpec> = listOf(
        BrandSpec(
            key = "wechat",
            displayName = "微信",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF07C160L,
            domains = listOf("weixin.qq.com", "wechat.com", "wx.qq.com"),
            packages = listOf("com.tencent.mm", "com.tencent.wework"),
            keywords = listOf("微信", "wechat", "weixin", "企业微信"),
            isPopular = true
        ),
        BrandSpec(
            key = "alipay",
            displayName = "支付宝",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF1677FFL,
            domains = listOf("alipay.com"),
            packages = listOf("com.eg.android.AlipayGphone"),
            keywords = listOf("支付宝", "alipay"),
            isPopular = true
        ),
        BrandSpec(
            key = "qq",
            displayName = "QQ",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF1EBAFCL,
            domains = listOf("qq.com", "im.qq.com", "mail.qq.com"),
            packages = listOf("com.tencent.mobileqq", "com.tencent.tim", "com.tencent.androidqqmail"),
            keywords = listOf("qq", "腾讯qq", "qq邮箱", "tim"),
            isPopular = true
        ),
        BrandSpec(
            key = "taobao",
            displayName = "淘宝",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFE94F20L,
            domains = listOf("taobao.com", "tmall.com"),
            packages = listOf("com.taobao.taobao", "com.tmall.wireless"),
            keywords = listOf("淘宝", "天猫", "taobao", "tmall"),
            isPopular = true
        ),
        BrandSpec(
            key = "bilibili",
            displayName = "哔哩哔哩",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFB7299L,
            domains = listOf("bilibili.com", "b23.tv"),
            packages = listOf("tv.danmaku.bili", "com.bilibili.app.in"),
            keywords = listOf("哔哩哔哩", "bilibili", "b站", "bili"),
            isPopular = true
        ),
        BrandSpec(
            key = "xiaohongshu",
            displayName = "小红书",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFF2442L,
            domains = listOf("xiaohongshu.com", "xhslink.com"),
            packages = listOf("com.xingin.xhs"),
            keywords = listOf("小红书", "xiaohongshu", "rednote"),
            isPopular = true
        ),
        BrandSpec(
            key = "weibo",
            displayName = "微博",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFE6162DL,
            domains = listOf("weibo.com", "weibo.cn", "sina.com.cn"),
            packages = listOf("com.sina.weibo", "com.weico.international"),
            keywords = listOf("微博", "新浪微博", "weibo", "sinaweibo"),
            isPopular = true
        ),
        BrandSpec(
            key = "zhihu",
            displayName = "知乎",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF0084FFL,
            domains = listOf("zhihu.com"),
            packages = listOf("com.zhihu.android"),
            keywords = listOf("知乎", "zhihu"),
            isPopular = true
        ),
        BrandSpec(
            key = "douban",
            displayName = "豆瓣",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF2D963DL,
            domains = listOf("douban.com"),
            packages = listOf("com.douban.frodo"),
            keywords = listOf("豆瓣", "douban"),
            isPopular = false
        ),
        BrandSpec(
            key = "baidu",
            displayName = "百度",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF2932E1L,
            domains = listOf("baidu.com", "pan.baidu.com"),
            packages = listOf("com.baidu.searchbox", "com.baidu.netdisk"),
            keywords = listOf("百度", "百度网盘", "baidu"),
            isPopular = true
        ),
        BrandSpec(
            key = "meituan",
            displayName = "美团",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFE5A000L,
            domains = listOf("meituan.com", "dianping.com"),
            packages = listOf("com.sankuai.meituan", "com.dianping.v1"),
            keywords = listOf("美团", "大众点评", "meituan"),
            isPopular = true
        ),
        BrandSpec(
            key = "neteasecloudmusic",
            displayName = "网易云音乐",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFD43C33L,
            domains = listOf("music.163.com", "163.com", "126.com", "netease.com"),
            packages = listOf("com.netease.cloudmusic", "com.netease.mail"),
            keywords = listOf("网易云音乐", "网易云", "网易", "163邮箱", "126邮箱", "netease"),
            isPopular = true
        ),
        BrandSpec(
            key = "kuaishou",
            displayName = "快手",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFF4906L,
            domains = listOf("kuaishou.com"),
            packages = listOf("com.smile.gifmaker"),
            keywords = listOf("快手", "kuaishou"),
            isPopular = false
        ),
        BrandSpec(
            key = "xiaomi",
            displayName = "小米",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFF6900L,
            domains = listOf("mi.com", "xiaomi.com", "miui.com"),
            packages = listOf("com.xiaomi.account", "com.xiaomi.shop", "com.xiaomi.smarthome"),
            keywords = listOf("小米", "米家", "xiaomi", "miui", "hyperos"),
            isPopular = true
        ),
        BrandSpec(
            key = "huawei",
            displayName = "华为",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFCF0A2CL,
            domains = listOf("huawei.com", "vmall.com", "huaweicloud.com"),
            packages = listOf("com.huawei.hwid", "com.vmall.client"),
            keywords = listOf("华为", "华为云", "huawei", "harmonyos"),
            isPopular = true
        ),
        BrandSpec(
            key = "honor",
            displayName = "荣耀",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF18181BL,
            domains = listOf("honor.com", "hihonor.com"),
            packages = listOf("com.hihonor.id"),
            keywords = listOf("荣耀", "honor"),
            isPopular = false
        ),
        BrandSpec(
            key = "oppo",
            displayName = "OPPO",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF2D683DL,
            domains = listOf("oppo.com", "heytap.com"),
            packages = listOf("com.heytap.usercenter", "com.oppo.store"),
            keywords = listOf("oppo", "欢太", "coloros"),
            isPopular = false
        ),
        BrandSpec(
            key = "vivo",
            displayName = "vivo",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF415FFFL,
            domains = listOf("vivo.com", "vivo.com.cn"),
            packages = listOf("com.bbk.account"),
            keywords = listOf("vivo", "iqoo"),
            isPopular = false
        ),
        BrandSpec(
            key = "oneplus",
            displayName = "一加",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFF5010CL,
            domains = listOf("oneplus.com", "oneplus.cn"),
            packages = listOf("com.oneplus.account"),
            keywords = listOf("一加", "oneplus"),
            isPopular = false
        ),
        BrandSpec(
            key = "meizu",
            displayName = "魅族",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFF4132L,
            domains = listOf("meizu.com", "flyme.cn"),
            packages = listOf("com.meizu.account"),
            keywords = listOf("魅族", "flyme", "meizu"),
            isPopular = false
        ),
        BrandSpec(
            key = "lenovo",
            displayName = "联想",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFE2231AL,
            domains = listOf("lenovo.com", "lenovo.com.cn"),
            packages = listOf("com.lenovo.leos.appstore"),
            keywords = listOf("联想", "lenovo"),
            isPopular = false
        ),
        BrandSpec(
            key = "dji",
            displayName = "大疆",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF1F2937L,
            domains = listOf("dji.com"),
            packages = listOf("dji.go.v5"),
            keywords = listOf("大疆", "dji"),
            isPopular = false
        ),
        BrandSpec(
            key = "alibabacloud",
            displayName = "阿里云",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFF6A00L,
            domains = listOf("aliyun.com", "alibabacloud.com", "alidns.com", "alipan.com", "aliyundrive.com"),
            packages = listOf("com.aliyun.mobile", "com.alicloud.databox"),
            keywords = listOf("阿里云", "阿里云盘", "aliyun", "alibabacloud"),
            isPopular = true
        ),
        BrandSpec(
            key = "bytedance",
            displayName = "字节跳动",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF3C8CFFL,
            domains = listOf("bytedance.com", "feishu.cn", "larksuite.com", "volcengine.com"),
            packages = listOf("com.ss.android.lark"),
            keywords = listOf("字节跳动", "飞书", "火山引擎", "bytedance", "feishu", "lark"),
            isPopular = false
        ),
        BrandSpec(
            key = "deepseek",
            displayName = "DeepSeek",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF5786FEL,
            domains = listOf("deepseek.com"),
            packages = listOf("com.deepseek.chat"),
            keywords = listOf("deepseek", "深度求索"),
            isPopular = true
        ),
        BrandSpec(
            key = "chinarailway",
            displayName = "铁路 12306",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFD9231EL,
            domains = listOf("12306.cn"),
            packages = listOf("com.MobileTicket"),
            keywords = listOf("12306", "中国铁路", "铁路12306"),
            isPopular = true
        ),
        BrandSpec(
            key = "mihoyo",
            displayName = "米哈游",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF4EA4DDL,
            domains = listOf("mihoyo.com", "miyoushe.com", "hoyoverse.com", "hoyolab.com"),
            packages = listOf("com.mihoyo.hyperion", "com.mihoyo.hoyolab"),
            keywords = listOf("米哈游", "米游社", "原神", "星穹铁道", "mihoyo", "hoyoverse"),
            isPopular = false
        ),
        BrandSpec(
            key = "juejin",
            displayName = "掘金",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFF007FFFL,
            domains = listOf("juejin.cn"),
            packages = listOf("com.daimajia.gold"),
            keywords = listOf("掘金", "稀土掘金", "juejin"),
            isPopular = false
        ),
        BrandSpec(
            key = "csdn",
            displayName = "CSDN",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFFC5531L,
            domains = listOf("csdn.net"),
            packages = listOf("net.csdn.csdnplus"),
            keywords = listOf("csdn"),
            isPopular = false
        ),
        BrandSpec(
            key = "gitee",
            displayName = "Gitee 码云",
            category = BrandCategory.DOMESTIC,
            colorArgb = 0xFFC71D23L,
            domains = listOf("gitee.com"),
            packages = listOf("net.oschina.app"),
            keywords = listOf("gitee", "码云"),
            isPopular = false
        ),
        BrandSpec(
            key = "google",
            displayName = "Google",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF4285F4L,
            domains = listOf("google.com", "google.com.hk", "google.co.jp", "accounts.google.com"),
            packages = listOf("com.google.android.gms", "com.google.android.googlequicksearchbox"),
            keywords = listOf("google", "谷歌"),
            isPopular = true
        ),
        BrandSpec(
            key = "gmail",
            displayName = "Gmail",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFEA4335L,
            domains = listOf("mail.google.com", "gmail.com"),
            packages = listOf("com.google.android.gm"),
            keywords = listOf("gmail"),
            isPopular = true
        ),
        BrandSpec(
            key = "googledrive",
            displayName = "Google Drive",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF4285F4L,
            domains = listOf("drive.google.com"),
            packages = listOf("com.google.android.apps.docs"),
            keywords = listOf("google drive", "googledrive"),
            isPopular = false
        ),
        BrandSpec(
            key = "googlegemini",
            displayName = "Gemini",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF8E75B2L,
            domains = listOf("gemini.google.com", "aistudio.google.com"),
            packages = listOf("com.google.android.apps.bard"),
            keywords = listOf("gemini", "ai studio"),
            isPopular = false
        ),
        BrandSpec(
            key = "apple",
            displayName = "Apple",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF18181BL,
            domains = listOf("apple.com", "appleid.apple.com"),
            packages = listOf("com.apple.android.music"),
            keywords = listOf("apple", "apple id", "苹果"),
            isPopular = true
        ),
        BrandSpec(
            key = "icloud",
            displayName = "iCloud",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF3693F3L,
            domains = listOf("icloud.com"),
            packages = emptyList(),
            keywords = listOf("icloud"),
            isPopular = false
        ),
        BrandSpec(
            key = "x",
            displayName = "X (Twitter)",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF14171AL,
            domains = listOf("x.com", "twitter.com"),
            packages = listOf("com.twitter.android"),
            keywords = listOf("twitter", "推特"),
            isPopular = true
        ),
        BrandSpec(
            key = "telegram",
            displayName = "Telegram",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF26A5E4L,
            domains = listOf("telegram.org", "t.me"),
            packages = listOf("org.telegram.messenger", "org.telegram.messenger.web", "tw.nekomimi.nekogram"),
            keywords = listOf("telegram", "电报", "纸飞机"),
            isPopular = true
        ),
        BrandSpec(
            key = "discord",
            displayName = "Discord",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF5865F2L,
            domains = listOf("discord.com", "discordapp.com"),
            packages = listOf("com.discord"),
            keywords = listOf("discord"),
            isPopular = true
        ),
        BrandSpec(
            key = "youtube",
            displayName = "YouTube",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFE62117L,
            domains = listOf("youtube.com", "youtu.be"),
            packages = listOf("com.google.android.youtube"),
            keywords = listOf("youtube", "油管"),
            isPopular = true
        ),
        BrandSpec(
            key = "instagram",
            displayName = "Instagram",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFFF0069L,
            domains = listOf("instagram.com"),
            packages = listOf("com.instagram.android"),
            keywords = listOf("instagram", "ins"),
            isPopular = true
        ),
        BrandSpec(
            key = "facebook",
            displayName = "Facebook",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF0866FFL,
            domains = listOf("facebook.com", "fb.com"),
            packages = listOf("com.facebook.katana"),
            keywords = listOf("facebook", "脸书"),
            isPopular = false
        ),
        BrandSpec(
            key = "meta",
            displayName = "Meta",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF0467DFL,
            domains = listOf("meta.com"),
            packages = emptyList(),
            keywords = listOf("meta"),
            isPopular = false
        ),
        BrandSpec(
            key = "threads",
            displayName = "Threads",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF18181BL,
            domains = listOf("threads.net", "threads.com"),
            packages = listOf("com.instagram.barcelona"),
            keywords = listOf("threads"),
            isPopular = false
        ),
        BrandSpec(
            key = "whatsapp",
            displayName = "WhatsApp",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF1DA851L,
            domains = listOf("whatsapp.com"),
            packages = listOf("com.whatsapp"),
            keywords = listOf("whatsapp"),
            isPopular = false
        ),
        BrandSpec(
            key = "signal",
            displayName = "Signal",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF3B45FDL,
            domains = listOf("signal.org"),
            packages = listOf("org.thoughtcrime.securesms"),
            keywords = listOf("signal"),
            isPopular = false
        ),
        BrandSpec(
            key = "line",
            displayName = "LINE",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF00C300L,
            domains = listOf("line.me"),
            packages = listOf("jp.naver.line.android"),
            keywords = listOf("line"),
            isPopular = false
        ),
        BrandSpec(
            key = "reddit",
            displayName = "Reddit",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFFF4500L,
            domains = listOf("reddit.com"),
            packages = listOf("com.reddit.frontpage"),
            keywords = listOf("reddit"),
            isPopular = true
        ),
        BrandSpec(
            key = "tiktok",
            displayName = "抖音 / TikTok",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF161823L,
            domains = listOf("tiktok.com", "douyin.com"),
            packages = listOf("com.ss.android.ugc.aweme", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"),
            keywords = listOf("抖音", "tiktok", "douyin"),
            isPopular = true
        ),
        BrandSpec(
            key = "spotify",
            displayName = "Spotify",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF169C46L,
            domains = listOf("spotify.com"),
            packages = listOf("com.spotify.music"),
            keywords = listOf("spotify", "声田"),
            isPopular = true
        ),
        BrandSpec(
            key = "netflix",
            displayName = "Netflix",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFE50914L,
            domains = listOf("netflix.com"),
            packages = listOf("com.netflix.mediaclient"),
            keywords = listOf("netflix", "奈飞", "网飞"),
            isPopular = true
        ),
        BrandSpec(
            key = "twitch",
            displayName = "Twitch",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF9146FFL,
            domains = listOf("twitch.tv"),
            packages = listOf("tv.twitch.android.app"),
            keywords = listOf("twitch"),
            isPopular = false
        ),
        BrandSpec(
            key = "pinterest",
            displayName = "Pinterest",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFBD081CL,
            domains = listOf("pinterest.com"),
            packages = listOf("com.pinterest"),
            keywords = listOf("pinterest"),
            isPopular = false
        ),
        BrandSpec(
            key = "bluesky",
            displayName = "Bluesky",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF1185FEL,
            domains = listOf("bsky.app", "bsky.social"),
            packages = listOf("xyz.blueskyweb.app"),
            keywords = listOf("bluesky", "bsky"),
            isPopular = false
        ),
        BrandSpec(
            key = "mastodon",
            displayName = "Mastodon",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF6364FFL,
            domains = listOf("mastodon.social"),
            packages = listOf("org.joinmastodon.android"),
            keywords = listOf("mastodon", "长毛象"),
            isPopular = false
        ),
        BrandSpec(
            key = "zoom",
            displayName = "Zoom",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF0B5CFFL,
            domains = listOf("zoom.us", "zoom.com"),
            packages = listOf("us.zoom.videomeetings"),
            keywords = listOf("zoom"),
            isPopular = false
        ),
        BrandSpec(
            key = "dropbox",
            displayName = "Dropbox",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF0061FFL,
            domains = listOf("dropbox.com"),
            packages = listOf("com.dropbox.android"),
            keywords = listOf("dropbox"),
            isPopular = false
        ),
        BrandSpec(
            key = "mega",
            displayName = "MEGA",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFD9272EL,
            domains = listOf("mega.nz", "mega.io"),
            packages = listOf("mega.privacy.android.app"),
            keywords = listOf("mega"),
            isPopular = false
        ),
        BrandSpec(
            key = "proton",
            displayName = "Proton",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF6D4AFFL,
            domains = listOf("proton.me", "protonmail.com", "proton.ch"),
            packages = listOf("ch.protonmail.android", "ch.protonvpn.android", "proton.android.pass"),
            keywords = listOf("proton", "protonmail", "protonpass"),
            isPopular = true
        ),
        BrandSpec(
            key = "tuta",
            displayName = "Tuta Mail",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF850122L,
            domains = listOf("tuta.com", "tutanota.com"),
            packages = listOf("de.tutao.tutanota"),
            keywords = listOf("tuta", "tutanota"),
            isPopular = false
        ),
        BrandSpec(
            key = "notion",
            displayName = "Notion",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF1F1F1FL,
            domains = listOf("notion.so", "notion.site"),
            packages = listOf("notion.id"),
            keywords = listOf("notion"),
            isPopular = true
        ),
        BrandSpec(
            key = "obsidian",
            displayName = "Obsidian",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF7C3AEDL,
            domains = listOf("obsidian.md"),
            packages = listOf("md.obsidian"),
            keywords = listOf("obsidian"),
            isPopular = false
        ),
        BrandSpec(
            key = "duolingo",
            displayName = "多邻国",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF48A800L,
            domains = listOf("duolingo.com"),
            packages = listOf("com.duolingo"),
            keywords = listOf("多邻国", "duolingo"),
            isPopular = false
        ),
        BrandSpec(
            key = "airbnb",
            displayName = "Airbnb",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFFF5A5FL,
            domains = listOf("airbnb.com", "airbnb.cn"),
            packages = listOf("com.airbnb.android"),
            keywords = listOf("airbnb", "爱彼迎"),
            isPopular = false
        ),
        BrandSpec(
            key = "uber",
            displayName = "Uber",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF18181BL,
            domains = listOf("uber.com"),
            packages = listOf("com.ubercab"),
            keywords = listOf("uber", "优步"),
            isPopular = false
        ),
        BrandSpec(
            key = "bookingdotcom",
            displayName = "Booking.com",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF003A9AL,
            domains = listOf("booking.com"),
            packages = listOf("com.booking"),
            keywords = listOf("booking"),
            isPopular = false
        ),
        BrandSpec(
            key = "ebay",
            displayName = "eBay",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFE53238L,
            domains = listOf("ebay.com"),
            packages = listOf("com.ebay.mobile"),
            keywords = listOf("ebay"),
            isPopular = false
        ),
        BrandSpec(
            key = "aliexpress",
            displayName = "速卖通",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFFF4747L,
            domains = listOf("aliexpress.com"),
            packages = listOf("com.alibaba.aliexpresshd"),
            keywords = listOf("aliexpress", "速卖通"),
            isPopular = false
        ),
        BrandSpec(
            key = "shopify",
            displayName = "Shopify",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF5E8E3EL,
            domains = listOf("shopify.com"),
            packages = listOf("com.shopify.mobile"),
            keywords = listOf("shopify"),
            isPopular = false
        ),
        BrandSpec(
            key = "medium",
            displayName = "Medium",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF18181BL,
            domains = listOf("medium.com"),
            packages = listOf("com.medium.reader"),
            keywords = listOf("medium"),
            isPopular = false
        ),
        BrandSpec(
            key = "patreon",
            displayName = "Patreon",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF18181BL,
            domains = listOf("patreon.com"),
            packages = listOf("com.patreon.android"),
            keywords = listOf("patreon"),
            isPopular = false
        ),
        BrandSpec(
            key = "wikipedia",
            displayName = "Wikipedia",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF27272AL,
            domains = listOf("wikipedia.org"),
            packages = listOf("org.wikipedia"),
            keywords = listOf("wikipedia", "维基百科"),
            isPopular = false
        ),
        BrandSpec(
            key = "wordpress",
            displayName = "WordPress",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFF21759BL,
            domains = listOf("wordpress.com", "wordpress.org"),
            packages = listOf("org.wordpress.android"),
            keywords = listOf("wordpress"),
            isPopular = false
        ),
        BrandSpec(
            key = "tesla",
            displayName = "Tesla",
            category = BrandCategory.INTERNATIONAL,
            colorArgb = 0xFFCC0000L,
            domains = listOf("tesla.com", "tesla.cn"),
            packages = listOf("com.teslamotors.tesla"),
            keywords = listOf("tesla", "特斯拉"),
            isPopular = false
        ),
        BrandSpec(
            key = "github",
            displayName = "GitHub",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF18181BL,
            domains = listOf("github.com", "githubusercontent.com"),
            packages = listOf("com.github.android"),
            keywords = listOf("github"),
            isPopular = true
        ),
        BrandSpec(
            key = "gitlab",
            displayName = "GitLab",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFFC6D26L,
            domains = listOf("gitlab.com"),
            packages = emptyList(),
            keywords = listOf("gitlab"),
            isPopular = true
        ),
        BrandSpec(
            key = "bitbucket",
            displayName = "Bitbucket",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF0052CCL,
            domains = listOf("bitbucket.org"),
            packages = emptyList(),
            keywords = listOf("bitbucket"),
            isPopular = false
        ),
        BrandSpec(
            key = "cloudflare",
            displayName = "Cloudflare",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFF38020L,
            domains = listOf("cloudflare.com", "dash.cloudflare.com"),
            packages = listOf("com.cloudflare.onedotonedotonedotone"),
            keywords = listOf("cloudflare", "cf"),
            isPopular = true
        ),
        BrandSpec(
            key = "claude",
            displayName = "Claude",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFD97757L,
            domains = listOf("claude.ai", "anthropic.com"),
            packages = listOf("com.anthropic.claude"),
            keywords = listOf("claude", "anthropic"),
            isPopular = true
        ),
        BrandSpec(
            key = "cursor",
            displayName = "Cursor",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF18181BL,
            domains = listOf("cursor.com", "cursor.sh"),
            packages = emptyList(),
            keywords = listOf("cursor"),
            isPopular = false
        ),
        BrandSpec(
            key = "perplexity",
            displayName = "Perplexity",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF1FB8CDL,
            domains = listOf("perplexity.ai"),
            packages = listOf("ai.perplexity.app.android"),
            keywords = listOf("perplexity"),
            isPopular = false
        ),
        BrandSpec(
            key = "huggingface",
            displayName = "Hugging Face",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFE09F00L,
            domains = listOf("huggingface.co"),
            packages = emptyList(),
            keywords = listOf("huggingface", "hugging face"),
            isPopular = false
        ),
        BrandSpec(
            key = "docker",
            displayName = "Docker",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF2496EDL,
            domains = listOf("docker.com", "hub.docker.com"),
            packages = emptyList(),
            keywords = listOf("docker"),
            isPopular = true
        ),
        BrandSpec(
            key = "vercel",
            displayName = "Vercel",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF18181BL,
            domains = listOf("vercel.com"),
            packages = emptyList(),
            keywords = listOf("vercel"),
            isPopular = false
        ),
        BrandSpec(
            key = "netlify",
            displayName = "Netlify",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF009485L,
            domains = listOf("netlify.com"),
            packages = emptyList(),
            keywords = listOf("netlify"),
            isPopular = false
        ),
        BrandSpec(
            key = "digitalocean",
            displayName = "DigitalOcean",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF0080FFL,
            domains = listOf("digitalocean.com"),
            packages = emptyList(),
            keywords = listOf("digitalocean"),
            isPopular = false
        ),
        BrandSpec(
            key = "vultr",
            displayName = "Vultr",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF007BFCL,
            domains = listOf("vultr.com"),
            packages = emptyList(),
            keywords = listOf("vultr"),
            isPopular = false
        ),
        BrandSpec(
            key = "hetzner",
            displayName = "Hetzner",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFD50C2DL,
            domains = listOf("hetzner.com", "hetzner.de"),
            packages = emptyList(),
            keywords = listOf("hetzner"),
            isPopular = false
        ),
        BrandSpec(
            key = "supabase",
            displayName = "Supabase",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF249361L,
            domains = listOf("supabase.com"),
            packages = emptyList(),
            keywords = listOf("supabase"),
            isPopular = false
        ),
        BrandSpec(
            key = "firebase",
            displayName = "Firebase",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFDD2C00L,
            domains = listOf("firebase.google.com", "firebase.com"),
            packages = emptyList(),
            keywords = listOf("firebase"),
            isPopular = false
        ),
        BrandSpec(
            key = "mongodb",
            displayName = "MongoDB",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF47A248L,
            domains = listOf("mongodb.com"),
            packages = emptyList(),
            keywords = listOf("mongodb"),
            isPopular = false
        ),
        BrandSpec(
            key = "figma",
            displayName = "Figma",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFF24E1EL,
            domains = listOf("figma.com"),
            packages = listOf("com.figma.mirror"),
            keywords = listOf("figma"),
            isPopular = false
        ),
        BrandSpec(
            key = "jetbrains",
            displayName = "JetBrains",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF18181BL,
            domains = listOf("jetbrains.com"),
            packages = emptyList(),
            keywords = listOf("jetbrains", "intellij"),
            isPopular = false
        ),
        BrandSpec(
            key = "linear",
            displayName = "Linear",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF5E6AD2L,
            domains = listOf("linear.app"),
            packages = emptyList(),
            keywords = listOf("linear"),
            isPopular = false
        ),
        BrandSpec(
            key = "jira",
            displayName = "Jira",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF0052CCL,
            domains = listOf("atlassian.com", "atlassian.net"),
            packages = listOf("com.atlassian.android.jira.core"),
            keywords = listOf("jira", "atlassian"),
            isPopular = false
        ),
        BrandSpec(
            key = "npm",
            displayName = "npm",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFCB3837L,
            domains = listOf("npmjs.com"),
            packages = emptyList(),
            keywords = listOf("npmjs", "npm"),
            isPopular = false
        ),
        BrandSpec(
            key = "pypi",
            displayName = "PyPI",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF3775A9L,
            domains = listOf("pypi.org"),
            packages = emptyList(),
            keywords = listOf("pypi"),
            isPopular = false
        ),
        BrandSpec(
            key = "stackoverflow",
            displayName = "Stack Overflow",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFF58025L,
            domains = listOf("stackoverflow.com"),
            packages = emptyList(),
            keywords = listOf("stackoverflow", "stack overflow"),
            isPopular = false
        ),
        BrandSpec(
            key = "postman",
            displayName = "Postman",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFFF6C37L,
            domains = listOf("postman.com"),
            packages = emptyList(),
            keywords = listOf("postman"),
            isPopular = false
        ),
        BrandSpec(
            key = "namecheap",
            displayName = "Namecheap",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFDE3723L,
            domains = listOf("namecheap.com"),
            packages = emptyList(),
            keywords = listOf("namecheap"),
            isPopular = false
        ),
        BrandSpec(
            key = "porkbun",
            displayName = "Porkbun",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFE05D5DL,
            domains = listOf("porkbun.com"),
            packages = emptyList(),
            keywords = listOf("porkbun"),
            isPopular = false
        ),
        BrandSpec(
            key = "tailscale",
            displayName = "Tailscale",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF242424L,
            domains = listOf("tailscale.com"),
            packages = listOf("com.tailscale.ipn"),
            keywords = listOf("tailscale"),
            isPopular = false
        ),
        BrandSpec(
            key = "synology",
            displayName = "群晖 Synology",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF475569L,
            domains = listOf("synology.com", "quickconnect.to"),
            packages = listOf("com.synology.DSfinder", "com.synology.projectkynapse"),
            keywords = listOf("群晖", "synology", "nas"),
            isPopular = false
        ),
        BrandSpec(
            key = "nextcloud",
            displayName = "Nextcloud",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF0082C9L,
            domains = listOf("nextcloud.com"),
            packages = listOf("com.nextcloud.client"),
            keywords = listOf("nextcloud"),
            isPopular = false
        ),
        BrandSpec(
            key = "plex",
            displayName = "Plex",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFFD49B00L,
            domains = listOf("plex.tv"),
            packages = listOf("com.plexapp.android"),
            keywords = listOf("plex"),
            isPopular = false
        ),
        BrandSpec(
            key = "jellyfin",
            displayName = "Jellyfin",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF00A4DCL,
            domains = listOf("jellyfin.org"),
            packages = listOf("org.jellyfin.mobile"),
            keywords = listOf("jellyfin"),
            isPopular = false
        ),
        BrandSpec(
            key = "homeassistant",
            displayName = "Home Assistant",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF18BCF2L,
            domains = listOf("home-assistant.io"),
            packages = listOf("io.homeassistant.companion.android"),
            keywords = listOf("homeassistant", "home assistant"),
            isPopular = false
        ),
        BrandSpec(
            key = "bitwarden",
            displayName = "Bitwarden",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF175DDCL,
            domains = listOf("bitwarden.com", "vaultwarden.net"),
            packages = listOf("com.x8bit.bitwarden"),
            keywords = listOf("bitwarden", "vaultwarden"),
            isPopular = false
        ),
        BrandSpec(
            key = "1password",
            displayName = "1Password",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF145FE4L,
            domains = listOf("1password.com"),
            packages = listOf("com.1password.android"),
            keywords = listOf("1password"),
            isPopular = false
        ),
        BrandSpec(
            key = "okta",
            displayName = "Okta",
            category = BrandCategory.DEVELOPER,
            colorArgb = 0xFF007DC1L,
            domains = listOf("okta.com"),
            packages = listOf("com.okta.android.auth"),
            keywords = listOf("okta"),
            isPopular = false
        ),
        BrandSpec(
            key = "steam",
            displayName = "Steam",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF171A21L,
            domains = listOf("steampowered.com", "steamcommunity.com"),
            packages = listOf("com.valvesoftware.android.steam.community"),
            keywords = listOf("steam", "蒸汽平台"),
            isPopular = true
        ),
        BrandSpec(
            key = "epicgames",
            displayName = "Epic Games",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF2A2A2EL,
            domains = listOf("epicgames.com"),
            packages = listOf("com.epicgames.portal"),
            keywords = listOf("epic", "epicgames"),
            isPopular = true
        ),
        BrandSpec(
            key = "playstation",
            displayName = "PlayStation",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF0070D1L,
            domains = listOf("playstation.com", "sonyentertainmentnetwork.com"),
            packages = listOf("com.scee.psxandroid"),
            keywords = listOf("playstation", "psn", "ps5", "索尼"),
            isPopular = false
        ),
        BrandSpec(
            key = "battledotnet",
            displayName = "战网 Battle.net",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF4381C3L,
            domains = listOf("battle.net", "blizzard.com"),
            packages = listOf("com.blizzard.messenger", "com.blizzard.bma"),
            keywords = listOf("战网", "暴雪", "battlenet", "battle.net", "blizzard"),
            isPopular = false
        ),
        BrandSpec(
            key = "ea",
            displayName = "EA",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF18181BL,
            domains = listOf("ea.com", "origin.com"),
            packages = emptyList(),
            keywords = listOf("electronic arts", "origin"),
            isPopular = false
        ),
        BrandSpec(
            key = "ubisoft",
            displayName = "育碧 Ubisoft",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF18181BL,
            domains = listOf("ubisoft.com"),
            packages = listOf("com.ubisoft.ubisoftconnect"),
            keywords = listOf("育碧", "ubisoft", "uplay"),
            isPopular = false
        ),
        BrandSpec(
            key = "riotgames",
            displayName = "拳头 Riot",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFFEB0029L,
            domains = listOf("riotgames.com"),
            packages = listOf("com.riotgames.mobile.leagueconnect"),
            keywords = listOf("拳头", "riot", "valorant", "英雄联盟"),
            isPopular = false
        ),
        BrandSpec(
            key = "roblox",
            displayName = "Roblox",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF18181BL,
            domains = listOf("roblox.com"),
            packages = listOf("com.roblox.client"),
            keywords = listOf("roblox", "罗布乐思"),
            isPopular = false
        ),
        BrandSpec(
            key = "gogdotcom",
            displayName = "GOG.com",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF86328AL,
            domains = listOf("gog.com"),
            packages = emptyList(),
            keywords = listOf("gog"),
            isPopular = false
        ),
        BrandSpec(
            key = "paypal",
            displayName = "PayPal",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF002991L,
            domains = listOf("paypal.com"),
            packages = listOf("com.paypal.android.p2pmobile"),
            keywords = listOf("paypal", "贝宝"),
            isPopular = true
        ),
        BrandSpec(
            key = "stripe",
            displayName = "Stripe",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF635BFFL,
            domains = listOf("stripe.com"),
            packages = listOf("com.stripe.android.dashboard"),
            keywords = listOf("stripe"),
            isPopular = false
        ),
        BrandSpec(
            key = "visa",
            displayName = "Visa",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF1A1F71L,
            domains = listOf("visa.com"),
            packages = emptyList(),
            keywords = listOf("visa"),
            isPopular = false
        ),
        BrandSpec(
            key = "mastercard",
            displayName = "Mastercard",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFFEB001BL,
            domains = listOf("mastercard.com"),
            packages = emptyList(),
            keywords = listOf("mastercard", "万事达"),
            isPopular = false
        ),
        BrandSpec(
            key = "wise",
            displayName = "Wise",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF163300L,
            domains = listOf("wise.com", "transferwise.com"),
            packages = listOf("com.transferwise.android"),
            keywords = listOf("wise", "transferwise"),
            isPopular = false
        ),
        BrandSpec(
            key = "revolut",
            displayName = "Revolut",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF191C1FL,
            domains = listOf("revolut.com"),
            packages = listOf("com.revolut.revolut"),
            keywords = listOf("revolut"),
            isPopular = false
        ),
        BrandSpec(
            key = "binance",
            displayName = "币安 Binance",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFFD99B00L,
            domains = listOf("binance.com", "binance.us"),
            packages = listOf("com.binance.dev"),
            keywords = listOf("币安", "binance"),
            isPopular = true
        ),
        BrandSpec(
            key = "coinbase",
            displayName = "Coinbase",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF0052FFL,
            domains = listOf("coinbase.com"),
            packages = listOf("com.coinbase.android"),
            keywords = listOf("coinbase"),
            isPopular = false
        ),
        BrandSpec(
            key = "okx",
            displayName = "OKX 欧易",
            category = BrandCategory.FINANCE_GAME,
            colorArgb = 0xFF121212L,
            domains = listOf("okx.com", "okex.com"),
            packages = listOf("com.okinc.okex.gp"),
            keywords = listOf("okx", "欧易", "okex"),
            isPopular = true
        )
    )

    val generalIcons: List<BrandSpec> = listOf(
        BrandSpec(
            key = "note",
            displayName = "安全笔记",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFFF59E0BL,
            keywords = listOf("笔记", "恢复码", "备忘", "note", "recovery"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_mail",
            displayName = "电子邮箱",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF2563EBL,
            keywords = listOf("邮箱", "邮件", "mail", "email", "outlook", "foxmail", "fastmail"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_bank",
            displayName = "银行账户",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF0F766EL,
            keywords = listOf("银行", "网银", "工商银行", "招商银行", "建设银行", "农业银行", "中国银行", "交通银行", "bank"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_card",
            displayName = "支付卡",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF7C3AEDL,
            keywords = listOf("银行卡", "信用卡", "储蓄卡", "支付", "card", "unionpay", "银联"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_cloud",
            displayName = "云服务",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFFEA580CL,
            domains = listOf("aws.amazon.com", "amazon.com", "cloud.tencent.com", "azure.com", "oracle.com"),
            keywords = listOf("云服务", "aws", "amazon", "腾讯云", "azure", "oracle", "cloud"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_server",
            displayName = "服务器 / SSH",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF334155L,
            keywords = listOf("服务器", "主机", "ssh", "vps", "linux", "server", "router", "路由器"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_wifi",
            displayName = "Wi-Fi / 网络",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF0284C7L,
            keywords = listOf("wifi", "wi-fi", "宽带", "无线网络", "vpn"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_shop",
            displayName = "购物 / 电商",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFFE11D48L,
            domains = listOf("jd.com", "pinduoduo.com", "yangkeduo.com"),
            packages = listOf("com.jingdong.app.mall", "com.xunmeng.pinduoduo"),
            keywords = listOf("京东", "拼多多", "购物", "商城", "jd", "shop"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_game",
            displayName = "游戏娱乐",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF6366F1L,
            domains = listOf("xbox.com", "nintendo.com", "minecraft.net"),
            keywords = listOf("游戏", "xbox", "nintendo", "任天堂", "switch", "minecraft", "game"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_work",
            displayName = "办公 / 企业",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF0369A1L,
            domains = listOf("microsoft.com", "live.com", "office.com", "slack.com", "dingtalk.com", "wps.cn", "wps.com"),
            packages = listOf("com.alibaba.android.rimet", "cn.wps.moffice_eng", "com.Slack"),
            keywords = listOf("微软", "microsoft", "office", "钉钉", "dingtalk", "wps", "slack", "公司", "办公", "oa"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_key",
            displayName = "密钥 / 令牌",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF059669L,
            keywords = listOf("密钥", "令牌", "token", "api", "pgp", "gpg", "passkey"),
            isGeneral = true
        ),
        BrandSpec(
            key = "general_shield",
            displayName = "安全验证",
            category = BrandCategory.GENERAL,
            colorArgb = 0xFF4F46E5L,
            keywords = listOf("验证器", "安全", "auth", "2fa", "totp", "security"),
            isGeneral = true
        )
    )

    val allSpecs: List<BrandSpec> = brands + generalIcons

    private val legacyAliases: Map<String, String> = mapOf(
        "sinaweibo" to "weibo",
        "aws" to "general_cloud"
    )

    private val byKey: Map<String, BrandSpec> = allSpecs.associateBy { it.key }

    fun findByKey(rawKey: String?): BrandSpec? {
        val normalized = rawKey?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return null
        val canonical = legacyAliases[normalized] ?: normalized
        return byKey[canonical]
    }

    fun isKnownKey(rawKey: String?): Boolean = findByKey(rawKey) != null

    /**
     * Soft curated fallback palette for unmatched titles (deterministic by title hash).
     */
    val fallbackPaletteArgb: List<Long> = listOf(
        0xFF4F46E5L, // Indigo
        0xFF0F766EL, // Teal
        0xFF2563EBL, // Blue
        0xFF7C3AEDL, // Violet
        0xFF059669L, // Emerald
        0xFFD97706L, // Amber
        0xFFE11D48L, // Rose
        0xFF475569L  // Slate
    )

    fun fallbackColorFor(seed: String): Long {
        if (seed.isBlank()) return fallbackPaletteArgb.first()
        var hash = 2166136261L
        for (ch in seed.trim().lowercase()) {
            hash = hash xor ch.code.toLong()
            hash *= 16777619L
        }
        val idx = ((hash and 0x7FFFFFFFL) % fallbackPaletteArgb.size).toInt()
        return fallbackPaletteArgb[idx]
    }
}
