package com.fsauth.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.ui.graphics.vector.ImageVector
import com.fsauth.app.R
import com.fsauth.app.data.repository.BrandCatalog

/**
 * UI-layer vector binding for [BrandCatalog].
 * Maps every built-in brand key to its offline Android VectorDrawable resource,
 * and every general icon key to a crisp Material Rounded ImageVector.
 */
object BrandIconRegistry {

    private val brandDrawables: Map<String, Int> = mapOf(
        "wechat" to R.drawable.ic_brand_wechat,
        "alipay" to R.drawable.ic_brand_alipay,
        "qq" to R.drawable.ic_brand_qq,
        "taobao" to R.drawable.ic_brand_taobao,
        "bilibili" to R.drawable.ic_brand_bilibili,
        "xiaohongshu" to R.drawable.ic_brand_xiaohongshu,
        "weibo" to R.drawable.ic_brand_weibo,
        "zhihu" to R.drawable.ic_brand_zhihu,
        "douban" to R.drawable.ic_brand_douban,
        "baidu" to R.drawable.ic_brand_baidu,
        "meituan" to R.drawable.ic_brand_meituan,
        "neteasecloudmusic" to R.drawable.ic_brand_neteasecloudmusic,
        "kuaishou" to R.drawable.ic_brand_kuaishou,
        "xiaomi" to R.drawable.ic_brand_xiaomi,
        "huawei" to R.drawable.ic_brand_huawei,
        "honor" to R.drawable.ic_brand_honor,
        "oppo" to R.drawable.ic_brand_oppo,
        "vivo" to R.drawable.ic_brand_vivo,
        "oneplus" to R.drawable.ic_brand_oneplus,
        "meizu" to R.drawable.ic_brand_meizu,
        "lenovo" to R.drawable.ic_brand_lenovo,
        "dji" to R.drawable.ic_brand_dji,
        "alibabacloud" to R.drawable.ic_brand_alibabacloud,
        "bytedance" to R.drawable.ic_brand_bytedance,
        "deepseek" to R.drawable.ic_brand_deepseek,
        "chinarailway" to R.drawable.ic_brand_chinarailway,
        "mihoyo" to R.drawable.ic_brand_mihoyo,
        "juejin" to R.drawable.ic_brand_juejin,
        "csdn" to R.drawable.ic_brand_csdn,
        "gitee" to R.drawable.ic_brand_gitee,
        "google" to R.drawable.ic_brand_google,
        "gmail" to R.drawable.ic_brand_gmail,
        "googledrive" to R.drawable.ic_brand_googledrive,
        "googlegemini" to R.drawable.ic_brand_googlegemini,
        "apple" to R.drawable.ic_brand_apple,
        "icloud" to R.drawable.ic_brand_icloud,
        "x" to R.drawable.ic_brand_x,
        "telegram" to R.drawable.ic_brand_telegram,
        "discord" to R.drawable.ic_brand_discord,
        "youtube" to R.drawable.ic_brand_youtube,
        "instagram" to R.drawable.ic_brand_instagram,
        "facebook" to R.drawable.ic_brand_facebook,
        "meta" to R.drawable.ic_brand_meta,
        "threads" to R.drawable.ic_brand_threads,
        "whatsapp" to R.drawable.ic_brand_whatsapp,
        "signal" to R.drawable.ic_brand_signal,
        "line" to R.drawable.ic_brand_line,
        "reddit" to R.drawable.ic_brand_reddit,
        "tiktok" to R.drawable.ic_brand_tiktok,
        "spotify" to R.drawable.ic_brand_spotify,
        "netflix" to R.drawable.ic_brand_netflix,
        "twitch" to R.drawable.ic_brand_twitch,
        "pinterest" to R.drawable.ic_brand_pinterest,
        "bluesky" to R.drawable.ic_brand_bluesky,
        "mastodon" to R.drawable.ic_brand_mastodon,
        "zoom" to R.drawable.ic_brand_zoom,
        "dropbox" to R.drawable.ic_brand_dropbox,
        "mega" to R.drawable.ic_brand_mega,
        "proton" to R.drawable.ic_brand_proton,
        "tuta" to R.drawable.ic_brand_tuta,
        "notion" to R.drawable.ic_brand_notion,
        "obsidian" to R.drawable.ic_brand_obsidian,
        "duolingo" to R.drawable.ic_brand_duolingo,
        "airbnb" to R.drawable.ic_brand_airbnb,
        "uber" to R.drawable.ic_brand_uber,
        "bookingdotcom" to R.drawable.ic_brand_bookingdotcom,
        "ebay" to R.drawable.ic_brand_ebay,
        "aliexpress" to R.drawable.ic_brand_aliexpress,
        "shopify" to R.drawable.ic_brand_shopify,
        "medium" to R.drawable.ic_brand_medium,
        "patreon" to R.drawable.ic_brand_patreon,
        "wikipedia" to R.drawable.ic_brand_wikipedia,
        "wordpress" to R.drawable.ic_brand_wordpress,
        "tesla" to R.drawable.ic_brand_tesla,
        "github" to R.drawable.ic_brand_github,
        "gitlab" to R.drawable.ic_brand_gitlab,
        "bitbucket" to R.drawable.ic_brand_bitbucket,
        "cloudflare" to R.drawable.ic_brand_cloudflare,
        "claude" to R.drawable.ic_brand_claude,
        "cursor" to R.drawable.ic_brand_cursor,
        "perplexity" to R.drawable.ic_brand_perplexity,
        "huggingface" to R.drawable.ic_brand_huggingface,
        "docker" to R.drawable.ic_brand_docker,
        "vercel" to R.drawable.ic_brand_vercel,
        "netlify" to R.drawable.ic_brand_netlify,
        "digitalocean" to R.drawable.ic_brand_digitalocean,
        "vultr" to R.drawable.ic_brand_vultr,
        "hetzner" to R.drawable.ic_brand_hetzner,
        "supabase" to R.drawable.ic_brand_supabase,
        "firebase" to R.drawable.ic_brand_firebase,
        "mongodb" to R.drawable.ic_brand_mongodb,
        "figma" to R.drawable.ic_brand_figma,
        "jetbrains" to R.drawable.ic_brand_jetbrains,
        "linear" to R.drawable.ic_brand_linear,
        "jira" to R.drawable.ic_brand_jira,
        "npm" to R.drawable.ic_brand_npm,
        "pypi" to R.drawable.ic_brand_pypi,
        "stackoverflow" to R.drawable.ic_brand_stackoverflow,
        "postman" to R.drawable.ic_brand_postman,
        "namecheap" to R.drawable.ic_brand_namecheap,
        "porkbun" to R.drawable.ic_brand_porkbun,
        "tailscale" to R.drawable.ic_brand_tailscale,
        "synology" to R.drawable.ic_brand_synology,
        "nextcloud" to R.drawable.ic_brand_nextcloud,
        "plex" to R.drawable.ic_brand_plex,
        "jellyfin" to R.drawable.ic_brand_jellyfin,
        "homeassistant" to R.drawable.ic_brand_homeassistant,
        "bitwarden" to R.drawable.ic_brand_bitwarden,
        "1password" to R.drawable.ic_brand_1password,
        "okta" to R.drawable.ic_brand_okta,
        "steam" to R.drawable.ic_brand_steam,
        "epicgames" to R.drawable.ic_brand_epicgames,
        "playstation" to R.drawable.ic_brand_playstation,
        "battledotnet" to R.drawable.ic_brand_battledotnet,
        "ea" to R.drawable.ic_brand_ea,
        "ubisoft" to R.drawable.ic_brand_ubisoft,
        "riotgames" to R.drawable.ic_brand_riotgames,
        "roblox" to R.drawable.ic_brand_roblox,
        "gogdotcom" to R.drawable.ic_brand_gogdotcom,
        "paypal" to R.drawable.ic_brand_paypal,
        "stripe" to R.drawable.ic_brand_stripe,
        "visa" to R.drawable.ic_brand_visa,
        "mastercard" to R.drawable.ic_brand_mastercard,
        "wise" to R.drawable.ic_brand_wise,
        "revolut" to R.drawable.ic_brand_revolut,
        "binance" to R.drawable.ic_brand_binance,
        "coinbase" to R.drawable.ic_brand_coinbase,
        "okx" to R.drawable.ic_brand_okx
    )

    private val generalVectors: Map<String, ImageVector> = mapOf(
        "note" to Icons.Rounded.Description,
        "general_mail" to Icons.Rounded.Email,
        "general_bank" to Icons.Rounded.AccountBalance,
        "general_card" to Icons.Rounded.CreditCard,
        "general_cloud" to Icons.Rounded.Cloud,
        "general_server" to Icons.Rounded.Dns,
        "general_wifi" to Icons.Rounded.Wifi,
        "general_shop" to Icons.Rounded.ShoppingBag,
        "general_game" to Icons.Rounded.SportsEsports,
        "general_work" to Icons.Rounded.Business,
        "general_key" to Icons.Rounded.Key,
        "general_shield" to Icons.Rounded.Shield
    )

    @DrawableRes
    fun drawableResFor(rawKey: String?): Int? {
        val spec = BrandCatalog.findByKey(rawKey) ?: return null
        return brandDrawables[spec.key]
    }

    fun generalVectorFor(rawKey: String?): ImageVector? {
        val spec = BrandCatalog.findByKey(rawKey) ?: return null
        return generalVectors[spec.key]
    }
}
