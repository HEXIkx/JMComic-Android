package com.jmcomic.android.core.protocol

/**
 * 与桌面端 config/global_config.py、config/config.py 对齐的协议常量。
 * 这些值属于协议层，不能随意改：服务端按同样的密钥/版本号校验请求。
 */
object JmConstants {
    const val PROJECT_NAME = "JMComic"
    const val APP_VERSION = "v1.3.8"
    const val HEADER_VER = "2.1.14"

    const val TOKEN_SECRET = "18comicAPP"
    const val TOKEN_SECRET_2 = "18comicAPPContent"
    const val DATA_SECRET = "185Hcomic3PAPP7R"
    const val DOMAIN_SECRET = "diosfjckwpqpdfjkvnqQjsik"

    const val PROXY_API_DOMAIN = "jm2-api.jpacg.cc"
    const val PROXY_IMG_DOMAIN = "jm2-img.jpacg.cc"
    const val CDN_API_URL = "https://www.cdngwc.net"
    const val CDN_IMG_URL = "https://cdn-msp.jmapiproxy3.cc"
    const val PROXY_API_URL = "https://www.cdngwc.net"
    const val PROXY_IMG_URL = "https://cdn-msp.jmapiproxy3.cc"
    const val JM_SERVER_URL = "https://rup4a04-c02.tos-cn-hongkong.bytepluses.com/newsvr-2025.txt"
    const val ECH_DOMAIN = "cloudflare-ech.com"

    const val WEB_URL = "https://comic18j-susu.com"

    val WEB_URLS = listOf(
        "https://comic18j-susu.com",
        "https://18comic.vip",
        "https://jmcomic.me",
        "https://18comic.tw",
        "https://jmcomic-zzz.org",
        "https://comic18j-nico.work",
        "https://comic18j-neo.com",
    )

    val API_URLS = listOf(
        "https://www.cdnbtd.cc",
        "https://www.cdnutc.cc",
        "https://www.cdngwc.net",
        "https://www.cdngwc.club",
    )

    val IMAGE_URLS = listOf(
        "https://cdn-msp.jmapiproxy1.cc",
        "https://cdn-msp.jmapiproxy3.cc",
        "https://cdn-msp.jmapinodeudzn.net",
        "https://cdn-msp.jmdanjonproxy.xyz",
    )

    val IMG_AUTO_HOSTS = listOf(
        "cdn-msp2.jmapiproxy1.cc",
        "cdn-msp2.jmapiproxy3.cc",
        "cdn-msp2.jmapinodeudzn.net",
        "cdn-msp3.jmapinodeudzn.net",
        "cdn-msp3.jmapiproxy1.cc",
        "cdn-msp3.jmapiproxy3.cc",
    )

    val UPDATE_HOSTS = listOf(
        "https://app.jpacg.cc/JMComic",
        "https://app2.jpacg.cc/JMComic",
        "https://app3.jpacg.cc/JMComic",
    )

    val DOH_URLS = listOf(
        "https://parse.jpacg.cc/parse",
        "https://doh.pub/dns-query",
        "https://parse2.jpacg.cc/parse",
        "https://parse3.jpacg.cc/parse",
        "https://dot.pub/dns-query",
    )

    val OTHER_CF_HOSTS = listOf(
        "raw3.jpacg.cc",
        "app3.jpacg.cc",
        "check.jpacg.cc",
        "parse3.jpacg.cc",
        "macapi1.com",
    )

    val BEST_CF_IPS = listOf(
        "104.18.40.104", "172.64.229.155", "198.41.208.26", "172.66.2.153",
        "8.35.211.230", "172.66.0.115", "188.164.248.227", "104.26.10.124",
        "172.67.73.123", "104.26.11.206", "104.26.1.248", "104.17.189.152",
        "104.17.173.109", "91.193.58.106", "104.17.61.57",
    )

    val PROXY_IPS = listOf(
        "158.180.231.216", "163.47.42.64", "43.170.8.95", "150.136.219.11",
        "159.89.91.17", "165.232.51.34", "172.174.11.248", "198.199.84.192",
        "43.153.105.7", "43.170.25.96", "103.7.138.56", "107.151.188.57",
        "107.172.32.207", "129.213.150.222", "147.75.230.33", "192.9.250.241",
        "47.251.95.178", "152.70.232.72", "95.216.46.85", "159.203.34.9",
        "107.172.145.153", "46.224.21.216", "91.99.20.251", "159.60.146.82",
        "204.168.238.95", "62.238.51.190",
    )

    const val UA_CONTENT =
        "Mozilla/5.0 (Linux; Android 7.1.2; DT1901A Build/N2G47O; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/86.0.4240.198 Mobile Safari/537.36"
    const val UA_WEB =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/114.0.0.0 Safari/537.36 Edg/114.0.1823.43"

    val API_TIMEOUTS = intArrayOf(2, 5, 7, 10)
    val IMG_TIMEOUTS = intArrayOf(2, 5, 7, 10, 15)

    const val THUMB_SUFFIX = "_3x4"
    const val SCRAMBLE_220980 = 220980L
    const val SCRAMBLE_268850 = 268850L
    const val SCRAMBLE_421926 = 421926L
}
