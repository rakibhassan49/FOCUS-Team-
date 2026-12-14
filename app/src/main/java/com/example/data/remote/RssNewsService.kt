package com.example.data.remote

import android.util.Xml
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min

enum class NewsTopicCategory {
    GUARDIAN,
    INSURANCE,
    BANK
}

data class NewsArticle(
    val title: String,
    val link: String,
    val sourceName: String,
    val publishedAt: String,
    val summary: String,
    val isGuardianRelated: Boolean,
    val publishedEpochMs: Long = 0L,
    val categoryLabel: String = "",
    val priorityRank: Int = 2
)

class RssNewsService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // 1. Strictly Guardian Life Insurance Bangladesh (Bangla ONLY, last 90 days, both য়/য় & বিমা/বীমা spellings)
    private val guardianBnFeeds = listOf(
        "https://news.google.com/rss/search?q=%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A7%9F%E0%A6%BE%E0%A6%A8+%E0%A6%B2%E0%A6%BE%E0%A6%87%E0%A6%AB%22+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A6%AF%E0%A6%BC%E0%A6%BE%E0%A6%A8+%E0%A6%B2%E0%A6%BE%E0%A6%87%E0%A6%AB%22+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=(%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A7%9F%E0%A6%BE%E0%A6%A8%22+OR+%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A6%AF%E0%A6%BC%E0%A6%BE%E0%A6%A8%22)+(%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+OR+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+OR+%E0%A6%87%E0%A6%A8%E0%A7%8D%E0%A6%B8%E0%A7%8D%E0%A6%AF%E0%A7%81%E0%A6%B0%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%B8+OR+%E0%A6%87%E0%A6%A8%E0%A6%B8%E0%A6%BF%E0%A6%93%E0%A6%B0%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%B8+OR+%E0%A6%87%E0%A6%A8%E0%A7%8D%E0%A6%B8%E0%A7%81%E0%A6%B0%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%B8)+%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=(%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A7%9F%E0%A6%BE%E0%A6%A8+%E0%A6%B2%E0%A6%BE%E0%A6%87%E0%A6%AB%22+OR+%22%E0%A6%97%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%A1%E0%A6%BF%E0%A6%AF%E0%A6%BC%E0%A6%BE%E0%A6%A8+%E0%A6%B2%E0%A6%BE%E0%A6%87%E0%A6%AB%22)+(%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+OR+%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+OR+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+OR+%E0%A6%A6%E0%A6%BE%E0%A6%AC%E0%A6%BF)+when:90d&hl=bn&gl=BD&ceid=BD:bn"
    )

    // 2. Bangladesh Insurance / Bima / IDRA sector news (Bangla ONLY, last 90 days)
    private val insuranceBnFeeds = listOf(
        "https://news.google.com/rss/search?q=(%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+OR+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+OR+%E0%A6%86%E0%A6%87%E0%A6%A1%E0%A6%BF%E0%A6%86%E0%A6%B0%E0%A6%8F)+(%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+OR+%E0%A6%A6%E0%A6%BE%E0%A6%AC%E0%A6%BF+OR+%E0%A6%AA%E0%A7%8D%E0%A6%B0%E0%A6%BF%E0%A6%AE%E0%A6%BF%E0%A7%9F%E0%A6%BE%E0%A6%AE+OR+%E0%A6%AA%E0%A6%B2%E0%A6%BF%E0%A6%B8%E0%A6%BF)+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=(%E0%A6%9C%E0%A7%80%E0%A6%AC%E0%A6%A8+%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+OR+%E0%A6%9C%E0%A7%80%E0%A6%AC%E0%A6%A8+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+OR+%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+%E0%A6%96%E0%A6%BE%E0%A6%A4+OR+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+%E0%A6%96%E0%A6%BE%E0%A6%A4)+%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=(%E0%A6%AC%E0%A7%80%E0%A6%AE%E0%A6%BE+OR+%E0%A6%AC%E0%A6%BF%E0%A6%AE%E0%A6%BE+OR+%E0%A6%87%E0%A6%A8%E0%A7%8D%E0%A6%B8%E0%A7%8D%E0%A6%AF%E0%A7%81%E0%A6%B0%E0%A7%87%E0%A6%A8%E0%A7%8D%E0%A6%B8)+(site:prothomalo.com+OR+site:insurancenews24.com+OR+site:bonikbarta.net+OR+site:jugantor.com+OR+site:samakal.com+OR+site:dhakapost.com)+when:90d&hl=bn&gl=BD&ceid=BD:bn"
    )

    // 3. Bangladesh Banking / Finance sector news (Bangla ONLY, last 90 days)
    private val bankBnFeeds = listOf(
        "https://news.google.com/rss/search?q=(%22%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+%E0%A6%AC%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%82%E0%A6%95%22+OR+%22%E0%A6%AC%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%82%E0%A6%95+%E0%A6%96%E0%A6%BE%E0%A6%A4%22+OR+%22%E0%A6%96%E0%A7%87%E0%A6%B2%E0%A6%BE%E0%A6%AA%E0%A6%BF+%E0%A6%8B%E0%A6%A3%22)+%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=%E0%A6%AC%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%82%E0%A6%95+(%E0%A6%AE%E0%A7%81%E0%A6%A6%E0%A7%8D%E0%A6%B0%E0%A6%BE%E0%A6%A8%E0%A7%80%E0%A6%A4%E0%A6%BF+OR+%E0%A6%B0%E0%A6%BF%E0%A6%9C%E0%A6%BE%E0%A6%B0%E0%A7%8D%E0%A6%AD+OR+%E0%A6%B0%E0%A7%87%E0%A6%AE%E0%A6%BF%E0%A6%9F%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%A8%E0%A7%8D%E0%A6%B8+OR+%E0%A6%86%E0%A6%AE%E0%A6%BE%E0%A6%A8%E0%A6%A4+OR+%E0%A6%B8%E0%A7%81%E0%A6%A6%E0%A6%B9%E0%A6%BE%E0%A6%B0)+%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+when:90d&hl=bn&gl=BD&ceid=BD:bn",
        "https://news.google.com/rss/search?q=(%22%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE%E0%A6%A6%E0%A7%87%E0%A6%B6+%E0%A6%AC%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%82%E0%A6%95%22+OR+%22%E0%A6%AC%E0%A7%8D%E0%A6%AF%E0%A6%BE%E0%A6%82%E0%A6%95+%E0%A6%96%E0%A6%BE%E0%A6%A4%22)+(site:prothomalo.com+OR+site:bonikbarta.net+OR+site:jugantor.com+OR+site:samakal.com+OR+site:dhakapost.com+OR+site:kalbela.com)+when:90d&hl=bn&gl=BD&ceid=BD:bn"
    )

    companion object {
        const val CURATED_NEWS_LIMIT = 30

        private val STOP_TOKENS = setOf(
            "ও", "এবং", "থেকে", "করে", "হয়", "হয়", "হয়েছে", "হয়েছে", "হবে",
            "জন্য", "করা", "এই", "নিয়ে", "নিয়ে", "দিয়ে", "দিয়ে", "তার", "সাথে",
            "সঙ্গে", "মধ্যে", "পরে", "নতুন", "আজ", "গত", "আর", "কিন্তু", "তবে",
            "একটি", "কোনো", "সকল", "প্রতি", "বলেন", "জানান", "জানিয়েছে", "জানিয়েছে"
        )

        private val UNTRUSTED_DOMAINS = listOf(
            "blogspot.", "wordpress.", "medium.com", "quora.com",
            "facebook.com", "fb.com", "youtube.com", "youtu.be",
            "tiktok.com", "tumblr.com", "substack.com", "reddit.com",
            "instagram.com", "pinterest.com"
        )

        // Foreign / Indian / West Bengal / International media blocked to ensure strictly Bangladesh news
        private val FOREIGN_OUTLET_KEYWORDS = listOf(
            "asianetnews", "anandabazar", "আনন্দবাজার", "eisamay", "এই সময়", "এই সময়",
            "abpananda", "এবিপি আনন্দ", "zeenews", "জি নিউজ", "news18", "নিউজ১৮",
            "hindustantimes", "হিন্দুস্তান টাইমস", "sangbadpratidin", "সংবাদ প্রতিদিন",
            "tv9bangla", "টিভি৯ বাংলা", "oneindia", "ওয়ানইন্ডিয়া", "ndtv", "এনডিটিভি",
            "indiatimes", "aajtak", "আজতক", "indiatoday", "bartamanpatrika", "বর্তমান পত্রিকা",
            "ganashakti", "গণশক্তি", "kolkata24x7", "indianexpress", "ইন্ডিয়ান এক্সপ্রেস",
            "bbc.", "বিবিসি", "dw.com", "ডয়চে ভেলে", "voabangla", "ভয়েস অফ আমেরিকা",
            "aljazeera", "আল জাজিরা", "reuters", "রয়টার্স", "theguardian.com", "guardian.co.uk",
            "nytimes", "washingtonpost", "cnn.com", "xinhua", "সিনহুয়া"
        )

        private val FOREIGN_GEOGRAPHY_MARKERS = listOf(
            "ভারতের", "ভারতে ", "ভারতীয়", "ভারতীয়", "পশ্চিমবঙ্গ", "কলকাতা", "মুম্বাই",
            "নয়াদিল্লি", "নয়াদিল্লি", "দিল্লি", "যোধপুর", "রিজার্ভ ব্যাংক অফ ইন্ডিয়া",
            "রিজার্ভ ব্যাংক অফ ইন্ডিয়া", "রিজার্ভ ব্যাংক অব ইন্ডিয়া", "রিজার্ভ ব্যাংক অব ইন্ডিয়া",
            "পাকিস্তান", "শ্রীলঙ্কা", "নেপাল", "ভুটান", "যুক্তরাষ্ট্রের", "যুক্তরাজ্যের",
            "ব্রিটেন", "লন্ডন", "ইউরোপ", "চীনের", "জাপানের", "মস্কো", "রাশিয়া", "রাশিয়া",
            "veer guardian", "ভীর গার্ডিয়ান", "বীর গার্ডিয়ান", "মোদী", "মমতা"
        )

        private val BANGLADESH_GEOGRAPHY_MARKERS = listOf(
            "বাংলাদেশ", "ঢাকা", "চট্টগ্রাম", "সিলেট", "খুলনা", "রাজশাহী", "বরিশাল",
            "রংপুর", "ময়মনসিংহ", "ময়মনসিংহ", "কুমিল্লা", "নারায়ণগঞ্জ", "নারায়ণগঞ্জ",
            "গাজীপুর", "টাকা", "কোটি টাকা", "আইডিআরএ", "idra", "গার্ডিয়ান লাইফ", "গার্ডিয়ান লাইফ",
            "সোনালী ব্যাংক", "রূপালী ব্যাংক", "অগ্রণী ব্যাংক", "জনতা ব্যাংক", "ইসলামী ব্যাংক",
            "ব্র্যাক ব্যাংক", "ডাচ-বাংলা", "সিটি ব্যাংক", "ইস্টার্ন ব্যাংক", "পূবালী ব্যাংক",
            "প্রাইম ব্যাংক", "মিউচুয়াল ট্রাস্ট", "এমটিবি", "এনআরবিসি", "ইউসিবি",
            "ফার্স্ট সিকিউরিটি", "মেঘনা লাইফ", "ন্যাশনাল লাইফ", "ডেল্টা লাইফ",
            "প্রগতি লাইফ", "পপুলার লাইফ", "সন্ধানী লাইফ", "জীবন বীমা কর্পোরেশন"
        )

        // Flagship Tier-0 Bangladeshi Outlets (Prothom Alo & Insurance News 24 + top leaders)
        private val TIER0_PRIORITY_KEYWORDS = listOf(
            "প্রথম আলো", "prothom alo", "prothomalo",
            "ইন্স্যুরেন্স নিউজ ২৪", "ইন্সুরেন্স নিউজ ২৪", "ইনস্যুরেন্স নিউজ ২৪",
            "ইন্স্যুরেন্সনিউজ২৪", "ইন্স্যুরেন্স নিউজ", "ইন্সুরেন্স নিউজ",
            "insurance news 24", "insurancenews24", "insurancenewsbd", "insurance news bd"
        )

        // Tier-1 Trusted Top Bangladeshi Newspapers, Business Dailies & National Portals
        private val TIER1_TRUSTED_KEYWORDS = listOf(
            "বণিক বার্তা", "bonik barta", "bonikbarta",
            "বিজনেস স্ট্যান্ডার্ড", "business standard", "tbsnews",
            "ফাইন্যান্সিয়াল এক্সপ্রেস", "ফাইন্যান্সিয়াল এক্সপ্রেস", "financial express", "thefinancialexpress",
            "শেয়ার বিজ", "শেয়ার বিজ", "share biz", "sharebiz",
            "শেয়ার নিউজ", "শেয়ার নিউজ", "sharenews24",
            "অর্থসূচক", "arthosuchak",
            "অর্থসংবাদ", "orthosongbad",
            "ব্যাংক বীমা অর্থনীতি", "bankbimaorthoniti",
            "বাণিজ্য প্রতিদিন", "banijjoprotidin",
            "জাতীয় অর্থনীতি", "জাতীয় অর্থনীতি", "jatiyoarthoniti",
            "অর্থনীতি প্রতিদিন", "arthoniteerpratidin",
            "বিজনেস আওয়ার", "বিজনেস আওয়ার", "businesshour24",
            "দৈনিক দেশ প্রতিক্ষণ", "দেশ প্রতিক্ষণ", "deshprotikhon",
            "রূপালী বাংলাদেশ", "রুপালী বাংলাদেশ", "rupalibangladesh",
            "যুগান্তর", "jugantor",
            "সমকাল", "samakal",
            "কালের কণ্ঠ", "কালের কন্ঠ", "kaler kantho", "kalerkantho",
            "ইত্তেফাক", "ittefaq",
            "ডেইলি স্টার", "daily star", "thedailystar",
            "বিডিনিউজ", "bdnews24",
            "বাংলা ট্রিবিউন", "bangla tribune", "banglatribune",
            "ঢাকা পোস্ট", "dhaka post", "dhakapost",
            "জাগো নিউজ", "জাগোনিউজ", "jagonews24", "jagonews",
            "ঢাকা ট্রিবিউন", "dhaka tribune", "dhakatribune",
            "সময় নিউজ", "সময় টিভি", "সময় নিউজ", "সময় টিভি", "somoy news", "somoynews",
            "যমুনা টিভি", "যমুনা নিউজ", "jamuna tv", "jamuna.tv",
            "চ্যানেল ২৪", "channel 24", "channel24bd",
            "এখন টিভি", "ekhon tv", "ekhon.tv",
            "ইনডিপেনডেন্ট", "independent24",
            "চ্যানেল আই", "channelionline",
            "দেশ রূপান্তর", "desh rupantor", "deshrupantor",
            "কালবেলা", "kalbela",
            "আমাদের সময়", "আমাদের সময়", "amader shomoy", "dainikamadershomoy",
            "সময়ের আলো", "সময়ের আলো", "shomoyeralo",
            "নয়া দিগন্ত", "নয়াদিগন্ত", "নয়া-দিগন্ত", "naya diganta", "dailynayadiganta",
            "আজকের পত্রিকা", "ajker patrika", "ajkerpatrika",
            "প্রতিদিনের বাংলাদেশ", "protidinerbangladesh",
            "খবরের কাগজ", "khoborerkagoj",
            "মানবজমিন", "manab zamin", "mzamin",
            "মানবকণ্ঠ", "manobkantha",
            "জনকণ্ঠ", "janakantha",
            "বাংলাদেশ প্রতিদিন", "bd-pratidin", "bangladesh pratidin",
            "বাংলানিউজ", "banglanews24",
            "সারাবাংলা", "sarabangla",
            "বার্তা২৪", "barta24",
            "রাইজিংবিডি", "risingbd",
            "ভোরের কাগজ", "bhorerkagoj", "bhorer kagoj",
            "ভোরের ডাক", "bhorerdak",
            "ইনকিলাব", "inqilab", "dailyinqilab",
            "যায়যায়দিন", "যায়যায়দিন", "jaijaidin",
            "দৈনিক বাংলা", "dainikbangla",
            "বাসস", "bssnews", "বাংলাদেশ সংবাদ সংস্থা",
            "ইউএনবি", "unb",
            "এনটিভি", "ntvbd",
            "আরটিভি", "rtvonline",
            "বাংলাভিশন", "banglavision",
            "একাত্তর", "ekattor",
            "ডিবিসি", "dbcnews",
            "নিউজ২৪", "news24bd",
            "সোনালী নিউজ", "সোনালি নিউজ", "sonalinews",
            "গ্রামের কাগজ", "gramerkagoj",
            "বাংলার আলো", "banglaralonews",
            "সিটিজেনস ভয়েস", "সিটিজেনস ভয়েস", "citizensvoicebd",
            "আজকের কণ্ঠস্বর", "ajkerkanthashor",
            "লেখাপড়া বিডি", "লেখাপড়া বিডি", "lekhaporabd",
            "গার্ডিয়ান লাইফ", "গার্ডিয়ান লাইফ", "guardianlife.com.bd"
        )

        fun containsBengaliScript(text: String): Boolean =
            text.any { it in '\u0980'..'\u09FF' }

        fun isStrictBengaliHeadline(title: String): Boolean {
            if (title.isBlank()) return false
            val bnCount = title.count { it in '\u0980'..'\u09FF' }
            val latinCount = title.count { it in 'a'..'z' || it in 'A'..'Z' }
            return bnCount >= 4 && bnCount >= latinCount * 2
        }

        private fun normalizeForMatch(raw: String): String =
            raw.lowercase(Locale.ROOT)
                .replace("\u09AF\u09BC", "\u09DF")
                .replace('\u09DF', '\u09AF')
                .replace('\u09DC', '\u09A1')
                .replace('\u09DD', '\u09A2')
                .replace(Regex("\\s+"), " ")
                .trim()

        /**
         * Strictly matches Guardian Life Insurance (গার্ডিয়ান লাইফ ইন্স্যুরেন্স),
         * never bare "Guardian" / "The Guardian" / generic non-insurance guardian stories.
         */
        fun isGuardianLifeInsurance(text: String): Boolean {
            val lower = text.lowercase(Locale.ROOT)
            val norm = normalizeForMatch(text)

            val explicitPhrase = norm.contains("গার্ডিযান লাইফ") ||
                norm.contains("গার্ডিযান-লাইফ") ||
                lower.contains("guardian life") ||
                lower.contains("guardianlife")

            if (explicitPhrase) return true

            val hasForeignOrSchoolGuardian = norm.contains("দ্য গার্ডিযান") ||
                norm.contains("দ্যা গার্ডিযান") ||
                lower.contains("the guardian") ||
                lower.contains("veer guardian") ||
                norm.contains("ভীর গার্ডিযান") ||
                norm.contains("বীর গার্ডিযান") ||
                norm.contains("হাই স্কুল") ||
                lower.contains("high school")
            if (hasForeignOrSchoolGuardian) return false

            val hasGuardianToken = norm.contains("গার্ডিযান") ||
                lower.contains("guardian")
            if (!hasGuardianToken) return false

            val hasInsuranceContext = norm.contains("লাইফ ইন্স্যুরেন্স") ||
                norm.contains("লাইফ ইন্সুরেন্স") ||
                norm.contains("লাইফ ইনস্যুরেন্স") ||
                norm.contains("লাইফ ইনসিওরেন্স") ||
                norm.contains("লাইফ ইনসুরেন্স") ||
                norm.contains("বীমা") ||
                norm.contains("বিমা") ||
                norm.contains("ইন্স্যুরেন্স") ||
                norm.contains("ইন্সুরেন্স") ||
                norm.contains("ইনস্যুরেন্স") ||
                norm.contains("ইনসিওরেন্স") ||
                norm.contains("ইনসুরেন্স") ||
                lower.contains("insurance") ||
                norm.contains("পলিসি") ||
                norm.contains("প্রিমিযাম") ||
                norm.contains("দাবি নিষ্পত্তি") ||
                norm.contains("দাবি পরিশোধ") ||
                norm.contains("অ্যাকচুয়ারি") ||
                norm.contains("অ্যাকচুযারি") ||
                norm.contains("অ্যাক্সিডেন্ট কেযার") ||
                norm.contains("গার্ডিযান শিল্ড") ||
                norm.contains("সিদীপ") ||
                norm.contains("এমটিবি নিও") ||
                norm.contains("বিকাশ")
            return hasInsuranceContext
        }

        /**
         * Rejects stories that mention generic "Guardian" / "গার্ডিয়ান" / "The Guardian"
         * without actually being about Guardian Life Insurance.
         */
        fun isNonLifeGuardianNoise(text: String): Boolean {
            val norm = normalizeForMatch(text)
            val mentionsAnyGuardian = norm.contains("গার্ডিযান") ||
                norm.contains("guardian")
            return mentionsAnyGuardian && !isGuardianLifeInsurance(text)
        }

        /**
         * Verifies that the news outlet is a trusted Bangladeshi newspaper/channel/journalism portal
         * and blocks foreign/Indian/West Bengal portals, blogs, social links, and unknown domains.
         */
        fun isTrustedNewsSource(sourceName: String, link: String = ""): Boolean {
            val combined = normalizeForMatch("$sourceName $link")
            if (combined.isBlank()) return false
            if (UNTRUSTED_DOMAINS.any { combined.contains(it) }) return false
            if (FOREIGN_OUTLET_KEYWORDS.any { combined.contains(normalizeForMatch(it)) }) return false
            if (sourceName.trim() == "সংবাদ মাধ্যম") return false

            val cleanSrc = normalizeForMatch(sourceName)
            val cleanLink = link.lowercase(Locale.ROOT)
            val checkPool = "$cleanSrc $cleanLink"
            val hasTrustedKeyword = TIER0_PRIORITY_KEYWORDS.any { checkPool.contains(normalizeForMatch(it)) } ||
                TIER1_TRUSTED_KEYWORDS.any { checkPool.contains(normalizeForMatch(it)) }
            val hasBdTld = cleanLink.contains(".com.bd") || cleanLink.contains(".org.bd") || cleanLink.contains(".net.bd")
            return hasTrustedKeyword || hasBdTld
        }

        fun isBangladeshRelevantNews(article: NewsArticle): Boolean {
            val sourceAndLink = normalizeForMatch("${article.sourceName} ${article.link}")
            if (FOREIGN_OUTLET_KEYWORDS.any { sourceAndLink.contains(normalizeForMatch(it)) }) {
                return false
            }
            val normText = normalizeForMatch("${article.title} ${article.summary}")
            val hasForeignMarker = FOREIGN_GEOGRAPHY_MARKERS.any { normText.contains(normalizeForMatch(it)) }
            if (!hasForeignMarker) return true
            return BANGLADESH_GEOGRAPHY_MARKERS.any { normText.contains(normalizeForMatch(it)) }
        }

        private fun hasInsuranceKeywords(normText: String): Boolean =
            normText.contains("বীমা") ||
                normText.contains("বিমা") ||
                normText.contains("ইন্স্যুরেন্স") ||
                normText.contains("ইন্সুরেন্স") ||
                normText.contains("ইনস্যুরেন্স") ||
                normText.contains("ইনসিওরেন্স") ||
                normText.contains("ইনসুরেন্স") ||
                normText.contains("আইডিআরএ") ||
                normText.contains("idra") ||
                normText.contains("insurance") ||
                normText.contains("পলিসি") ||
                normText.contains("প্রিমিযাম") ||
                normText.contains("অ্যাকচুয়ারি") ||
                normText.contains("অ্যাকচুযারি")

        private fun hasBankingKeywords(normText: String): Boolean =
            normText.contains("ব্যাংক") ||
                normText.contains("ব্যাংকিং") ||
                normText.contains("bank") ||
                normText.contains("খেলাপি ঋণ") ||
                normText.contains("মুদ্রানীতি") ||
                normText.contains("রিজার্ভ") ||
                normText.contains("রেমিট্যান্স") ||
                normText.contains("সুদহার") ||
                normText.contains("আমানত") ||
                normText.contains("তারল্য")

        fun hasInsuranceOrBankingTopic(article: NewsArticle): Boolean {
            val fullText = "${article.title} ${article.summary}"
            if (isGuardianLifeInsurance(fullText)) return true
            val norm = normalizeForMatch(fullText)
            return hasInsuranceKeywords(norm) || hasBankingKeywords(norm)
        }

        fun isEligibleBangladeshBengaliNews(article: NewsArticle): Boolean {
            val fullText = "${article.title} ${article.summary}"
            return article.link.isNotBlank() &&
                isStrictBengaliHeadline(article.title) &&
                isTrustedNewsSource(article.sourceName, article.link) &&
                !isNonLifeGuardianNoise(fullText) &&
                isBangladeshRelevantNews(article) &&
                hasInsuranceOrBankingTopic(article)
        }

        /**
         * Returns outlet priority rank (0 = Prothom Alo / Insurance News 24, 1 = Top Bangladeshi Trusted Outlets, 2 = Other).
         */
        fun trustedOutletPriority(sourceName: String, link: String = ""): Int {
            val checkPool = "${normalizeForMatch(sourceName)} ${link.lowercase(Locale.ROOT)}"
            if (TIER0_PRIORITY_KEYWORDS.any { checkPool.contains(normalizeForMatch(it)) }) return 0
            if (TIER1_TRUSTED_KEYWORDS.any { checkPool.contains(normalizeForMatch(it)) }) return 1
            return 2
        }

        fun classifyCategory(article: NewsArticle): NewsTopicCategory {
            val rawText = "${article.title} ${article.categoryLabel} ${article.summary}"
            if (isGuardianLifeInsurance(rawText)) {
                return NewsTopicCategory.GUARDIAN
            }
            val norm = normalizeForMatch(rawText)
            if (hasInsuranceKeywords(norm)) {
                return NewsTopicCategory.INSURANCE
            }
            if (hasBankingKeywords(norm)) {
                return NewsTopicCategory.BANK
            }
            return if (article.priorityRank == 1) NewsTopicCategory.INSURANCE else NewsTopicCategory.BANK
        }

        private fun normalizeTitleForMatch(raw: String): String {
            return raw.lowercase(Locale.ROOT)
                .replace("\u09AF\u09BC", "\u09DF")
                .replace('\u09DF', '\u09AF')
                .replace(Regex("[\\p{P}\\p{S}]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun tokenizeTitle(normalizedTitle: String): Set<String> {
            return normalizedTitle
                .split(" ")
                .asSequence()
                .map { it.trim() }
                .filter { it.length >= 2 && it !in STOP_TOKENS }
                .toSet()
        }

        private fun isSameEventTitle(
            normA: String,
            tokensA: Set<String>,
            normB: String,
            tokensB: Set<String>
        ): Boolean {
            if (normA.isBlank() || normB.isBlank()) return false
            if (normA == normB) return true
            if (tokensA.isEmpty() || tokensB.isEmpty()) return false

            val intersection = tokensA.count { it in tokensB }
            if (intersection < 4) return false
            val union = tokensA.size + tokensB.size - intersection
            val jaccard = intersection.toDouble() / union.toDouble()
            val overlap = intersection.toDouble() / min(tokensA.size, tokensB.size).toDouble()

            return jaccard >= 0.62 || (intersection >= 5 && overlap >= 0.72)
        }

        /**
         * Removes foreign/non-BD outlets, untrusted portals, off-topic stories, non-Guardian-Life generic
         * guardian noise, non-Bengali stories, and same-event duplicates across outlets.
         */
        fun deduplicateSameEventStories(articles: List<NewsArticle>): List<NewsArticle> {
            val rankedCandidates = articles
                .filter { isEligibleBangladeshBengaliNews(it) }
                .map { article ->
                    val cat = classifyCategory(article)
                    val tag = when (cat) {
                        NewsTopicCategory.GUARDIAN -> "গার্ডিয়ান লাইফ শীর্ষ সংবাদ"
                        NewsTopicCategory.INSURANCE -> "বাংলাদেশ বীমা ও আইডিআরএ"
                        NewsTopicCategory.BANK -> "বাংলাদেশ ব্যাংক ও অর্থ খাত"
                    }
                    article.copy(
                        isGuardianRelated = (cat == NewsTopicCategory.GUARDIAN),
                        priorityRank = cat.ordinal,
                        categoryLabel = tag
                    )
                }
                .distinctBy { it.link }
                .sortedWith(
                    compareBy<NewsArticle> { if (classifyCategory(it) == NewsTopicCategory.GUARDIAN) 0 else 1 }
                        .thenByDescending { if (it.publishedEpochMs > 0L) it.publishedEpochMs else Long.MIN_VALUE }
                        .thenBy { trustedOutletPriority(it.sourceName, it.link) }
                        .thenByDescending { it.summary.length }
                )

            val kept = mutableListOf<Triple<NewsArticle, String, Set<String>>>()
            for (candidate in rankedCandidates) {
                val norm = normalizeTitleForMatch(candidate.title)
                val tokens = tokenizeTitle(norm)
                val alreadyCovered = kept.any { (_, existingNorm, existingTokens) ->
                    isSameEventTitle(norm, tokens, existingNorm, existingTokens)
                }
                if (!alreadyCovered) {
                    kept += Triple(candidate, norm, tokens)
                }
            }
            return kept.map { it.first }
        }

        /**
         * Curates up to [maxTotal] (~30) unique Bangladesh Bengali news events strictly within the last 3 months
         * ([cutoffMs], Asia/Dhaka):
         * 1. Priority 1 (ALWAYS at the top, highest share): Guardian Life Insurance.
         * 2. Below Guardian Life: Bangladesh Insurance / Bima / IDRA and Bangladesh Bank news.
         * Latest published news ([publishedEpochMs] descending) ALWAYS stays on top within Guardian and within remaining items.
         */
        fun sortAndLimitMonthlyOrLatest20(
            articles: List<NewsArticle>,
            cutoffMs: Long,
            maxTotal: Int = CURATED_NEWS_LIMIT
        ): List<NewsArticle> {
            val uniqueStories = deduplicateSameEventStories(articles)
            if (uniqueStories.isEmpty()) return emptyList()

            val recentStories = uniqueStories.filter {
                it.publishedEpochMs == 0L || it.publishedEpochMs >= cutoffMs
            }
            if (recentStories.isEmpty()) return emptyList()

            fun categoryComparator(): Comparator<NewsArticle> =
                compareByDescending<NewsArticle> { if (it.publishedEpochMs > 0L) it.publishedEpochMs else Long.MIN_VALUE }
                    .thenBy { trustedOutletPriority(it.sourceName, it.link) }

            val guardianList = recentStories
                .filter { classifyCategory(it) == NewsTopicCategory.GUARDIAN }
                .sortedWith(categoryComparator())
            val insuranceList = recentStories
                .filter { classifyCategory(it) == NewsTopicCategory.INSURANCE }
                .sortedWith(categoryComparator())
            val bankList = recentStories
                .filter { classifyCategory(it) == NewsTopicCategory.BANK }
                .sortedWith(categoryComparator())

            val guardianMaxShare = if (insuranceList.isEmpty() && bankList.isEmpty()) {
                maxTotal
            } else {
                maxOf(10, (maxTotal * 50) / 100)
            }
            val selectedGuardian = guardianList.take(guardianMaxShare)
            val remaining = (maxTotal - selectedGuardian.size).coerceAtLeast(0)
            if (remaining == 0) return selectedGuardian

            val selectedInsurance: List<NewsArticle>
            val selectedBank: List<NewsArticle>
            when {
                insuranceList.isNotEmpty() && bankList.isNotEmpty() -> {
                    val approxInsShare = (remaining * 2 + 1) / 3
                    val maxInsVsGuardian = if (selectedGuardian.size >= 10) {
                        (selectedGuardian.size - 1).coerceAtLeast(1)
                    } else {
                        remaining - 1
                    }
                    val targetIns = minOf(
                        insuranceList.size,
                        approxInsShare
                            .coerceAtMost(maxInsVsGuardian)
                            .coerceAtMost(remaining - 1)
                            .coerceAtLeast(1)
                    )
                    val maxBankAllowed = minOf(
                        bankList.size,
                        (targetIns - 1).coerceAtLeast(0),
                        remaining - targetIns
                    )
                    selectedInsurance = insuranceList.take(targetIns)
                    selectedBank = bankList.take(maxBankAllowed)
                }
                insuranceList.isNotEmpty() -> {
                    selectedInsurance = insuranceList.take(remaining)
                    selectedBank = emptyList()
                }
                else -> {
                    selectedInsurance = emptyList()
                    selectedBank = bankList.take(remaining)
                }
            }

            val combined = (selectedGuardian + selectedInsurance + selectedBank).toMutableList()
            val usedLinks = combined.mapTo(HashSet()) { it.link }
            if (combined.size < maxTotal) {
                (guardianList + insuranceList + bankList)
                    .asSequence()
                    .filter { it.link !in usedLinks }
                    .take(maxTotal - combined.size)
                    .forEach {
                        combined += it
                        usedLinks += it.link
                    }
            }
            return combined
                .take(maxTotal)
                .sortedWith(
                    compareBy<NewsArticle> { if (classifyCategory(it) == NewsTopicCategory.GUARDIAN) 0 else 1 }
                        .thenByDescending { if (it.publishedEpochMs > 0L) it.publishedEpochMs else Long.MIN_VALUE }
                        .thenBy { trustedOutletPriority(it.sourceName, it.link) }
                )
        }
    }

    suspend fun fetchLiveNews(): Result<List<NewsArticle>> = withContext(Dispatchers.IO) {
        runCatching {
            val threeMonthCutoffMs = ZonedDateTime.now(BangladeshTime.BD_ZONE)
                .minusMonths(3)
                .toInstant()
                .toEpochMilli()

            val allRaw = coroutineScope {
                val jobs = buildList {
                    guardianBnFeeds.forEach { url ->
                        add(async { fetchFeed(url, defaultPriority = 0, forceCategory = NewsTopicCategory.GUARDIAN, cutoffMs = threeMonthCutoffMs) })
                    }
                    insuranceBnFeeds.forEach { url ->
                        add(async { fetchFeed(url, defaultPriority = 1, forceCategory = NewsTopicCategory.INSURANCE, cutoffMs = threeMonthCutoffMs) })
                    }
                    bankBnFeeds.forEach { url ->
                        add(async { fetchFeed(url, defaultPriority = 2, forceCategory = NewsTopicCategory.BANK, cutoffMs = threeMonthCutoffMs) })
                    }
                }
                jobs.awaitAll().flatten()
            }

            sortAndLimitMonthlyOrLatest20(allRaw, threeMonthCutoffMs, CURATED_NEWS_LIMIT)
        }
    }

    private fun fetchFeed(
        url: String,
        defaultPriority: Int,
        forceCategory: NewsTopicCategory,
        cutoffMs: Long
    ): List<NewsArticle> {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "FOCUS-Android-Reader/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return emptyList()
                parseRss(body, defaultPriority, forceCategory, cutoffMs)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseRss(
        xml: String,
        defaultPriority: Int,
        forceCategory: NewsTopicCategory,
        cutoffMs: Long = 0L
    ): List<NewsArticle> {
        val articles = mutableListOf<NewsArticle>()
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))

        var eventType = parser.eventType
        var insideItem = false
        var title = ""
        var link = ""
        var pubDate = ""
        var source = ""
        var sourceUrl = ""
        var description = ""

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "item" -> {
                            insideItem = true
                            title = ""
                            link = ""
                            pubDate = ""
                            source = ""
                            sourceUrl = ""
                            description = ""
                        }
                        "title" -> if (insideItem) title = parser.nextText().trim()
                        "link" -> if (insideItem) link = parser.nextText().trim()
                        "pubDate" -> if (insideItem) pubDate = parser.nextText().trim()
                        "source" -> if (insideItem) {
                            sourceUrl = parser.getAttributeValue(null, "url").orEmpty().trim()
                            source = parser.nextText().trim()
                        }
                        "description" -> if (insideItem) {
                            // Strip Google News related-cluster <ol>...</ol> lists so secondary stories don't pollute classification
                            description = parser.nextText()
                                .replace(Regex("(?is)<ol[^>]*>.*?</ol>"), " ")
                                .replace(Regex("<li[^>]*>"), "\n• ")
                                .replace(Regex("<br\\s*/?>"), "\n")
                                .replace(Regex("<[^>]*>"), " ")
                                .replace("&nbsp;", " ")
                                .replace("&amp;", "&")
                                .replace("&quot;", "\"")
                                .replace("&#39;", "'")
                                .replace(Regex("[ \\t\\x0B\\f\\r]+"), " ")
                                .replace(Regex("\\n\\s*\\n+"), "\n")
                                .trim()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "item" && insideItem) {
                        insideItem = false
                        if (title.isNotBlank() && link.isNotBlank()) {
                            val cleanSource = source.ifBlank {
                                title.substringAfterLast(" - ", "").trim()
                            }
                            val cleanTitle = if (cleanSource.isNotBlank() && title.contains(" - $cleanSource")) {
                                title.substringBeforeLast(" - $cleanSource").trim()
                            } else title

                            val trustLinkHint = sourceUrl.ifBlank { link }
                            val epochMs = parsePubDateEpochMs(pubDate)
                            val withinCutoff = cutoffMs <= 0L || epochMs == 0L || epochMs >= cutoffMs

                            if (withinCutoff && isStrictBengaliHeadline(cleanTitle) && isTrustedNewsSource(cleanSource, trustLinkHint)) {
                                val combinedText = "$cleanTitle $description"
                                if (!isNonLifeGuardianNoise(combinedText)) {
                                    val isGuardian = isGuardianLifeInsurance(combinedText)
                                    val allowGuardianFeed = forceCategory != NewsTopicCategory.GUARDIAN || isGuardian

                                    val draft = NewsArticle(
                                        title = cleanTitle,
                                        link = link,
                                        sourceName = cleanSource,
                                        publishedAt = "",
                                        summary = description.trim(),
                                        isGuardianRelated = isGuardian,
                                        publishedEpochMs = epochMs,
                                        priorityRank = if (isGuardian) 0 else defaultPriority
                                    )

                                    if (allowGuardianFeed &&
                                        isBangladeshRelevantNews(draft) &&
                                        hasInsuranceOrBankingTopic(draft)
                                    ) {
                                        val cat = classifyCategory(draft)
                                        val formattedDateBn = if (epochMs > 0L) {
                                            val localDate = Instant.ofEpochMilli(epochMs)
                                                .atZone(BangladeshTime.BD_ZONE)
                                                .toLocalDate()
                                            BangladeshTime.formatDisplayDate(BangladeshTime.formatDateIso(localDate))
                                        } else {
                                            pubDate.take(22)
                                        }

                                        val categoryTag = when (cat) {
                                            NewsTopicCategory.GUARDIAN -> "গার্ডিয়ান লাইফ শীর্ষ সংবাদ"
                                            NewsTopicCategory.INSURANCE -> "বাংলাদেশ বীমা ও আইডিআরএ"
                                            NewsTopicCategory.BANK -> "বাংলাদেশ ব্যাংক ও অর্থ খাত"
                                        }

                                        val enrichedDetail = buildString {
                                            val raw = description.trim()
                                            if (raw.isNotBlank()) {
                                                append(raw)
                                            }
                                            if (raw.length < 90) {
                                                if (isNotEmpty()) append("\n")
                                                append(
                                                    when (cat) {
                                                        NewsTopicCategory.GUARDIAN -> "সূত্র: $cleanSource • গার্ডিয়ান লাইফ ইন্স্যুরেন্স সংশ্লিষ্ট এই সাম্প্রতিক বাংলাদেশি সংবাদটি পলিসি ও গ্রাহক সেবায় গুরুত্বপূর্ণ।"
                                                        NewsTopicCategory.INSURANCE -> "সূত্র: $cleanSource • বাংলাদেশের জীবন বীমা ও নিয়ন্ত্রক খাতের সাম্প্রতিক নীতিমালা ও পরিস্থিতি সম্পর্কে জানতে মূল সংবাদ পড়ুন।"
                                                        NewsTopicCategory.BANK -> "সূত্র: $cleanSource • বাংলাদেশের ব্যাংক ও আর্থিক খাতের সাম্প্রতিক সিদ্ধান্ত ও বাজার পরিস্থিতি জানতে মূল সংবাদ পড়ুন।"
                                                    }
                                                )
                                            }
                                        }.take(1600)

                                        articles.add(
                                            draft.copy(
                                                publishedAt = formattedDateBn,
                                                summary = enrichedDetail,
                                                isGuardianRelated = (cat == NewsTopicCategory.GUARDIAN),
                                                categoryLabel = categoryTag,
                                                priorityRank = cat.ordinal
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return articles.take(60)
    }

    internal fun parsePubDateEpochMs(raw: String): Long {
        val text = raw.trim()
        if (text.isBlank()) return 0L

        runCatching {
            return ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toInstant()
                .toEpochMilli()
        }
        runCatching {
            return Instant.parse(text).toEpochMilli()
        }
        runCatching {
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                .toInstant()
                .toEpochMilli()
        }

        val zonedPatterns = listOf(
            "EEE, d MMM yyyy HH:mm:ss z",
            "EEE, dd MMM yyyy HH:mm:ss z",
            "EEE, d MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "d MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss z",
            "yyyy-MM-dd'T'HH:mm:ssZ",
            "yyyy-MM-dd HH:mm:ss Z"
        )
        for (pattern in zonedPatterns) {
            runCatching {
                val fmt = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
                return ZonedDateTime.parse(text, fmt).toInstant().toEpochMilli()
            }
        }

        val localPatterns = listOf(
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd"
        )
        for (pattern in localPatterns) {
            runCatching {
                if (pattern == "yyyy-MM-dd") {
                    return java.time.LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE)
                        .atStartOfDay(BangladeshTime.BD_ZONE)
                        .toInstant()
                        .toEpochMilli()
                }
                val fmt = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
                return LocalDateTime.parse(text, fmt)
                    .atZone(BangladeshTime.BD_ZONE)
                    .toInstant()
                    .toEpochMilli()
            }
        }
        return 0L
    }
}
