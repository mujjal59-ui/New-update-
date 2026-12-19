package com.example.service

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * L.X.R 4-Tier System Architecture & 51-Category Public API Brain Registry.
 *
 * Source Reference: https://github.com/public-apis/public-apis.git (51 Categories)
 * Policy:
 * - Free API Priority: Auth-free (NONE) + HTTPS/CORS APIs are always prioritized first.
 * - Dynamic Selection: All 51 categories live in Brain's registry, but each query selects only the relevant API(s).
 * - Honest Failures: If offline, rate-limited, or unconfigured, returns real status ("FAILED" / "BLOCKED"), never mock data.
 */
enum class LxrArchitectureTier(
  val tierNumber: Int,
  val titleEn: String,
  val summaryBn: String,
) {
  PHONE_OPERATOR(
    1,
    "Phone Operator (Android Native Engine)",
    "অ্যাপস ওপেন/নিয়ন্ত্রণ, কন্টাক্ট, কল/SMS, নোটিফিকেশন, ফাইল ও ফোল্ডার, ক্যামেরা/মাইক, BT/Wi-Fi, লাইভ GPS ও স্ক্রিন রিডিং",
  ),
  INTELLIGENCE_ENGINE(
    2,
    "Intelligence Engine (Multi-Agent AI Engine)",
    "১৫ জন স্পেশালিস্ট এজেন্ট + এক্সট্রা ক্রিটিক্যাল নেটওয়ার্ক + ৫১-ক্যাটাগরি Public API রিসার্চ ও ফ্যাক্ট-চেকিং",
  ),
  AUTOMATION_ENGINE(
    3,
    "Automation Engine (Universal API & File Automation)",
    "স্মার্ট রুল-বেইজড API রাউটিং, অটোনমাস মাল্টি-স্টেপ ওয়ার্কফ্লো এবং Download PDF/ফাইল অর্গানাইজার",
  ),
  CREATION_ENGINE(
    4,
    "Creation Engine (Apps • Video • YouTube SEO)",
    "Apps Create (GitHub Search, Security Analyzer, ZIP Backup, AAB/APK), Video Studio (২২ ক্যামেরা মুভমেন্ট) এবং YouTube SEO",
  ),
}

enum class LxrApiAuthType(val labelEn: String, val priorityWeight: Int) {
  NONE("No Auth (Free Priority)", 0),
  API_KEY("API Key Required", 2),
  OAUTH("Token Auth Required", 3),
}

data class PublicApiEntry(
  val id: String,
  val name: String,
  val categoryId: String,
  val baseUrl: String,
  val authType: LxrApiAuthType,
  val httpsSupported: Boolean = true,
  val corsSupported: Boolean = true,
  val summaryBn: String,
  val isLiveExecutable: Boolean = false,
)

data class PublicApiCategorySpec(
  val index: Int,
  val id: String,
  val titleEn: String,
  val titleBn: String,
  val keywords: List<String>,
  val apis: List<PublicApiEntry>,
)

data class PublicApiExecutionResult(
  val status: String, // "PASS", "FAILED", "BLOCKED"
  val query: String,
  val selectedCategory: PublicApiCategorySpec,
  val selectedApi: PublicApiEntry?,
  val fallbackApisConsidered: List<String> = emptyList(),
  val summaryBn: String,
  val sourceUrls: List<String> = emptyList(),
  val rawExcerpt: String = "",
  val latencyMs: Long = 0L,
  val usedCriticalAgents: List<String> = emptyList(),
)

data class GitHubRepoResult(
  val fullName: String,
  val description: String,
  val htmlUrl: String,
  val stars: Int,
  val language: String,
  val licenseName: String,
  val gradleHint: String,
)

object LxrPublicApiBrainRegistry {

  val ALL_51_CATEGORIES: List<PublicApiCategorySpec> = listOf(
    cat(
      1, "animals", "Animals", "প্রাণী ও জীবজগৎ",
      listOf("animal", "dog", "cat", "bird", "wildlife", "পাখি", "প্রাণী", "কুকুর", "বিড়াল"),
      api("dog_ceo", "Dog CEO API", "animals", "https://dog.ceo/api", LxrApiAuthType.NONE, "কুকুরের প্রজাতি ও তথ্য", true),
      api("cat_fact", "Cat Facts API", "animals", "https://catfact.ninja", LxrApiAuthType.NONE, "বিড়াল সম্পর্কে মজার তথ্য", true),
    ),
    cat(
      2, "anime", "Anime", "অ্যানিমে ও মাঙ্গা",
      listOf("anime", "manga", "naruto", "one piece", "অ্যানিমে", "কার্টুন", "জাপানি"),
      api("jikan", "Jikan (MyAnimeList Unofficial)", "anime", "https://api.jikan.moe/v4", LxrApiAuthType.NONE, "অ্যানিমে ও মাঙ্গা রেটিং/তথ্য", true),
      api("animechan", "Animechan Quotes", "anime", "https://animechan.io/api/v1", LxrApiAuthType.NONE, "অ্যানিমে ডায়লগ ও উক্তি"),
    ),
    cat(
      3, "anti_malware", "Anti-Malware", "অ্যান্টি-ম্যালওয়্যার ও ভাইরাস",
      listOf("malware", "phishing", "virus", "url scan", "ম্যালওয়্যার", "ভাইরাস", "ফিশিং"),
      api("urlhaus", "URLhaus Abuse.ch", "anti_malware", "https://urlhaus-api.abuse.ch/v1", LxrApiAuthType.NONE, "ক্ষতিকর URL ও ম্যালওয়্যার চেক"),
      api("virustotal", "VirusTotal", "anti_malware", "https://www.virustotal.com/api/v3", LxrApiAuthType.API_KEY, "ফাইল/ডোমেইন স্ক্যান (কী প্রয়োজন)"),
    ),
    cat(
      4, "art_design", "Art & Design", "আর্ট, রঙ ও ডিজাইন",
      listOf("art", "museum", "painting", "design", "color", "palette", "আর্ট", "ডিজাইন", "রঙ"),
      api("met_museum", "Metropolitan Museum of Art", "art_design", "https://collectionapi.metmuseum.org/public/collection/v1", LxrApiAuthType.NONE, "জাদুঘর ও চিত্রকর্ম তথ্য", true),
      api("artic", "Art Institute of Chicago", "art_design", "https://api.artic.edu/api/v1", LxrApiAuthType.NONE, "পাবলিক ডোমেইন আর্টওয়ার্ক", true),
    ),
    cat(
      5, "auth", "Authentication & Authorization", "অথেনটিকেশন ও টোকেন",
      listOf("oauth", "jwt", "auth", "identity", "login", "লগইন", "টোকেন"),
      api("stytch", "Stytch Auth", "auth", "https://api.stytch.com", LxrApiAuthType.API_KEY, "পাসওয়ার্ডলেস অথেনটিকেশন"),
      api("auth0", "Auth0 Management", "auth", "https://auth0.com/docs/api", LxrApiAuthType.API_KEY, "আইডেন্টিটি ও টোকেন"),
    ),
    cat(
      6, "blockchain", "Blockchain", "ব্লকচেইন ও ওয়েব৩",
      listOf("blockchain", "web3", "eth", "smart contract", "ব্লকচেইন"),
      api("blockstream", "Blockstream Bitcoin API", "blockchain", "https://blockstream.info/api", LxrApiAuthType.NONE, "বিটকয়েন ব্লক ও ট্রানজেকশন"),
      api("alchemy", "Alchemy Web3", "blockchain", "https://docs.alchemy.com", LxrApiAuthType.API_KEY, "ইথেরিয়াম নোড ও NFT"),
    ),
    cat(
      7, "books", "Books", "বই, সাহিত্য ও কুরআন",
      listOf("book", "author", "novel", "library", "quran", "surah", "বই", "লেখক", "সাহিত্য", "কুরআন", "সূরা"),
      api("openlibrary", "Open Library Search", "books", "https://openlibrary.org", LxrApiAuthType.NONE, "বই ও লেখক খোঁজার ফ্রি ডেটাবেস", true),
      api("gutendex", "Gutendex (Project Gutenberg)", "books", "https://gutendex.com", LxrApiAuthType.NONE, "ফ্রি ই-বুক ক্যাটালগ", true),
      api("alquran_cloud", "AlQuran Cloud API", "books", "https://api.alquran.cloud/v1", LxrApiAuthType.NONE, "আল-কুরআন আয়াত ও অনুবাদ", true),
    ),
    cat(
      8, "business", "Business", "ব্যবসা ও কোম্পানি তথ্য",
      listOf("business", "company", "startup", "corporate", "ব্যবসা", "কোম্পানি"),
      api("clearbit_logo", "Company Domain & Brand Lookup", "business", "https://autocomplete.clearbit.com/v1", LxrApiAuthType.NONE, "কোম্পানি ডোমেইন সার্চ"),
      api("opencorporates", "OpenCorporates", "business", "https://api.opencorporates.com", LxrApiAuthType.API_KEY, "গ্লোবাল কোম্পানি রেজিস্ট্রি"),
    ),
    cat(
      9, "calendar", "Calendar", "ক্যালেন্ডার ও ছুটির দিন",
      listOf("holiday", "calendar", "date", "festival", "ছুটি", "ক্যালেন্ডার", "তারিখ"),
      api("nager_date", "Nager.Date Public Holidays", "calendar", "https://date.nager.at/api/v3", LxrApiAuthType.NONE, "আন্তর্জাতিক সরকারি ছুটির দিন", true),
      api("aladhan", "AlAdhan Islamic Hijri Calendar", "calendar", "https://api.aladhan.com/v1", LxrApiAuthType.NONE, "হিজরি তারিখ ও নামাজের সময়সূচি", true),
    ),
    cat(
      10, "cloud_storage", "Cloud Storage & File Sharing", "ক্লাউড স্টোরেজ ও ফাইল শেয়ারিং",
      listOf("cloud", "storage", "file share", "drive", "upload", "ড্রাইভ", "ফাইল শেয়ার"),
      api("file_io", "0x0 / File Sharing Spec", "cloud_storage", "https://api.gofile.io", LxrApiAuthType.NONE, "পাবলিক ফাইল শেয়ারিং"),
      api("google_drive_ref", "Google Drive REST", "cloud_storage", "https://www.googleapis.com/drive/v3", LxrApiAuthType.OAUTH, "ক্লাউড ড্রাইভ টোকেন API"),
    ),
    cat(
      11, "ci_cd", "Continuous Integration", "সিআই/সিডি ও অটো-বিল্ড",
      listOf("ci", "cd", "actions", "build pipeline", "অটো বিল্ড", "ডিপ্লয়"),
      api("github_actions", "GitHub Actions REST", "ci_cd", "https://api.github.com", LxrApiAuthType.OAUTH, "ওপেন সোর্স বিল্ড ওয়ার্কফ্লো"),
      api("circleci", "CircleCI API", "ci_cd", "https://circleci.com/api/v2", LxrApiAuthType.API_KEY, "বিল্ড অটোমেশন"),
    ),
    cat(
      12, "cryptocurrency", "Cryptocurrency", "ক্রিপ্টোকারেন্সি ও মার্কেট",
      listOf("bitcoin", "btc", "crypto", "ethereum", "coin", "বিটকয়েন", "ক্রিপ্টো"),
      api("coingecko_free", "CoinGecko Public Ping/Market", "cryptocurrency", "https://api.coingecko.com/api/v3", LxrApiAuthType.NONE, "ক্রিপ্টো মার্কেট প্রাইস", true),
      api("coinpaprika", "Coinpaprika API", "cryptocurrency", "https://api.coinpaprika.com/v1", LxrApiAuthType.NONE, "ফ্রি ক্রিপ্টো মার্কেট তথ্য"),
    ),
    cat(
      13, "currency_exchange", "Currency Exchange", "মুদ্রা বিনিময় হার (FX)",
      listOf("usd", "bdt", "eur", "currency", "exchange", "forex", "dollar", "taka", "টাকা", "ডলার", "বিনিময়"),
      api("frankfurter", "Frankfurter ECB FX API", "currency_exchange", "https://api.frankfurter.app", LxrApiAuthType.NONE, "লাইভ ফরেক্স বিনিময় হার (কী ছাড়া)", true),
      api("er_api", "Open Exchange Rates Public", "currency_exchange", "https://open.er-api.com/v6", LxrApiAuthType.NONE, "১৬০+ মুদ্রার লাইভ রেট (BDT সহ)", true),
    ),
    cat(
      14, "data_validation", "Data Validation", "ডেটা ভ্যালিডেশন ও যাচাই",
      listOf("validate", "email check", "iban", "phone check", "যাচাই", "ভ্যালিডেট"),
      api("disify", "Disify Disposable Email Check", "data_validation", "https://www.disify.com/api", LxrApiAuthType.NONE, "ইমেইল ফরম্যাট ও ডিসপোজেবল যাচাই"),
      api("abstract_val", "Abstract Validation", "data_validation", "https://www.abstractapi.com", LxrApiAuthType.API_KEY, "ভ্যালিডেশন স্যুট"),
    ),
    cat(
      15, "development", "Development", "ডেভেলপমেন্ট ও কোডিং টুলস",
      listOf("dev", "developer", "sdk", "gradle", "maven", "api docs", "কোডিং", "ডেভেলপার"),
      api("github_api_dev", "GitHub REST API (Public)", "development", "https://api.github.com", LxrApiAuthType.NONE, "পাবলিক রিপো, রিলিজ ও কোড তথ্য", true),
      api("maven_central", "Maven Central Search API", "development", "https://search.maven.org/solrsearch", LxrApiAuthType.NONE, "অ্যান্ড্রয়েড/কটলিন লাইব্রেরি ভার্সন", true),
    ),
    cat(
      16, "dictionaries", "Dictionaries", "অভিধান ও শব্দার্থ",
      listOf("meaning", "definition", "dictionary", "word", "synonym", "অর্থ", "শব্দ", "ডিকশনারি", "মানে"),
      api("free_dictionary", "Free Dictionary API", "dictionaries", "https://api.dictionaryapi.dev/api/v2", LxrApiAuthType.NONE, "ইংরেজি শব্দের অর্থ, উচ্চারণ ও উদাহরণ", true),
      api("wiktionary", "Wiktionary REST", "dictionaries", "https://en.wiktionary.org/api/rest_v1", LxrApiAuthType.NONE, "বহুভাষিক শব্দকোষ"),
    ),
    cat(
      17, "documents_productivity", "Documents & Productivity", "ডকুমেন্ট, পিডিএফ ও প্রোডাক্টিভিটি",
      listOf("pdf", "document", "markdown", "notes", "productivity", "ডকুমেন্ট", "পিডিএফ", "নোট"),
      api("wikipedia_summary", "Wikipedia Knowledge & Summary", "documents_productivity", "https://en.wikipedia.org/api/rest_v1", LxrApiAuthType.NONE, "বিশ্বকোষীয় তথ্য ও সংক্ষিপ্তসার", true),
      api("qrserver", "GoQR Generator API", "documents_productivity", "https://api.qrserver.com/v1", LxrApiAuthType.NONE, "তাৎক্ষণিক QR কোড URL"),
    ),
    cat(
      18, "email", "Email", "ইমেইল অটোমেশন ও মেসেজিং",
      listOf("email", "smtp", "mail", "ইমেইল", "মেইল"),
      api("mail_tm", "Mail.tm Open Mail Spec", "email", "https://api.mail.tm", LxrApiAuthType.NONE, "টেম্প মেইল ডোমেইন পরীক্ষা"),
      api("resend", "Resend Transactional Email", "email", "https://api.resend.com", LxrApiAuthType.API_KEY, "অ্যাপ ইমেইল পাঠানো"),
    ),
    cat(
      19, "entertainment", "Entertainment", "বিনোদন, কুইজ ও মিম",
      listOf("joke", "meme", "trivia", "quiz", "fun", "বিনোদন", "কৌতুক", "কুইজ"),
      api("opentdb", "Open Trivia DB", "entertainment", "https://opentdb.com", LxrApiAuthType.NONE, "জিকে ও কুইজ প্রশ্ন", true),
      api("jokeapi", "JokeAPI v2 Safe Mode", "entertainment", "https://v2.jokeapi.dev", LxrApiAuthType.NONE, "পরিচ্ছন্ন ইংরেজি জোকস"),
    ),
    cat(
      20, "environment", "Environment", "পরিবেশ, জলবায়ু ও এয়ার কোয়ালিটি",
      listOf("environment", "air quality", "aqi", "pollution", "climate", "পরিবেশ", "বায়ু", "দূষণ", "জলবায়ু"),
      api("open_meteo_aqi", "Open-Meteo Air Quality", "environment", "https://air-quality-api.open-meteo.com/v1", LxrApiAuthType.NONE, "লাইভ AQI ও পরিবেশ তথ্য", true),
      api("openaq", "OpenAQ Environmental", "environment", "https://api.openaq.org/v2", LxrApiAuthType.API_KEY, "গ্লোবাল এয়ার কোয়ালিটি"),
    ),
    cat(
      21, "events", "Events", "ইভেন্ট ও কনফারেন্স",
      listOf("event", "concert", "meetup", "ইভেন্ট", "অনুষ্ঠান"),
      api("wikimedia_onthisday", "Wikimedia On This Day", "events", "https://api.wikimedia.org/feed/v1", LxrApiAuthType.NONE, "আজকের ঐতিহাসিক ঘটনা"),
      api("ticketmaster", "Ticketmaster Discovery", "events", "https://app.ticketmaster.com/discovery/v2", LxrApiAuthType.API_KEY, "আন্তর্জাতিক ইভেন্ট"),
    ),
    cat(
      22, "finance", "Finance", "ফিন্যান্স ও অর্থনীতি",
      listOf("finance", "stock", "economy", "inflation", "gdp", "অর্থনীতি", "শেয়ার", "ফিন্যান্স"),
      api("worldbank_fin", "World Bank Indicator API", "finance", "https://api.worldbank.org/v2", LxrApiAuthType.NONE, "দেশের অর্থনৈতিক সূচক", true),
      api("alphavantage", "Alpha Vantage", "finance", "https://www.alphavantage.co", LxrApiAuthType.API_KEY, "স্টক মার্কেট ডেটা"),
    ),
    cat(
      23, "food_drink", "Food & Drink", "খাবার, রেসিপি ও পুষ্টি",
      listOf("food", "recipe", "cook", "meal", "biryani", "খাবার", "রেসিপি", "রান্না"),
      api("themealdb", "TheMealDB Open Recipe API", "food_drink", "https://www.themealdb.com/api/json/v1/1", LxrApiAuthType.NONE, "আন্তর্জাতিক রেসিপি ও উপকরণ", true),
      api("openfoodfacts", "Open Food Facts", "food_drink", "https://world.openfoodfacts.org/api/v2", LxrApiAuthType.NONE, "প্যাকেটজাত খাবারের পুষ্টিগুণ"),
    ),
    cat(
      24, "games_comics", "Games & Comics", "গেমস ও কমিকস",
      listOf("game", "chess", "pokemon", "comic", "গেম", "দাবা", "কমিক্স"),
      api("freetogame", "FreeToGame Open Catalog", "games_comics", "https://www.freetogame.com/api", LxrApiAuthType.NONE, "ফ্রি গেমের তালিকা", true),
      api("pokeapi", "PokeAPI", "games_comics", "https://pokeapi.co/api/v2", LxrApiAuthType.NONE, "পোকেমন ক্যারেক্টার ডেটা"),
    ),
    cat(
      25, "geocoding", "Geocoding", "জিওকোডিং, মানচিত্র ও দেশ",
      listOf("map", "country", "city", "latitude", "longitude", "capital", "মানচিত্র", "দেশ", "রাজধানী", "অবস্থান"),
      api("restcountries", "REST Countries v3.1", "geocoding", "https://restcountries.com/v3.1", LxrApiAuthType.NONE, "বিশ্বের সকল দেশের তথ্য, রাজধানী ও মুদ্রা", true),
      api("open_meteo_geo", "Open-Meteo Geocoding", "geocoding", "https://geocoding-api.open-meteo.com/v1", LxrApiAuthType.NONE, "শহর ও অক্ষাংশ-দ্রাঘিমাংশ নির্ণয়", true),
      api("nominatim", "OpenStreetMap Nominatim", "geocoding", "https://nominatim.openstreetmap.org", LxrApiAuthType.NONE, "ঠিকানা ও প্লেস জিওকোডিং"),
    ),
    cat(
      26, "government", "Government", "সরকারি তথ্য ও বিশ্ব সংস্থা",
      listOf("government", "gov", "census", "parliament", "সরকারি", "বিশ্বব্যাংক"),
      api("worldbank_gov", "World Bank Open Data", "government", "https://api.worldbank.org/v2", LxrApiAuthType.NONE, "সরকারি ও জনমিতি পরিসংখ্যান", true),
      api("usa_census", "DataUSA Public API", "government", "https://datausa.io/api", LxrApiAuthType.NONE, "পাবলিক ডেটা"),
    ),
    cat(
      27, "health", "Health", "স্বাস্থ্য, ওষুধ ও চিকিৎসা তথ্য",
      listOf("health", "disease", "medicine", "hospital", "nutrition", "স্বাস্থ্য", "ওষুধ", "চিকিৎসা", "রোগ"),
      api("disease_sh", "Disease.sh Open Health Stats", "health", "https://disease.sh/v3", LxrApiAuthType.NONE, "গ্লোবাল স্বাস্থ্য পরিসংখ্যান", true),
      api("openfda", "OpenFDA Drug Label API", "health", "https://api.fda.gov/drug", LxrApiAuthType.NONE, "ওষুধ ও পার্শ্বপ্রতিক্রিয়া তথ্য", true),
    ),
    cat(
      28, "jobs", "Jobs", "চাকরি ও ক্যারিয়ার",
      listOf("job", "career", "remote", "hiring", "salary", "চাকরি", "ক্যারিয়ার", "নিয়োগ"),
      api("remotive", "Remotive Open Remote Jobs", "jobs", "https://remotive.com/api", LxrApiAuthType.NONE, "রিমোট টেক ও ক্রিয়েটিভ চাকরি", true),
      api("arbeitnow", "Arbeitnow Job Board API", "jobs", "https://www.arbeitnow.com/api", LxrApiAuthType.NONE, "গ্লোবাল জব পোস্টিং ফিড"),
    ),
    cat(
      29, "machine_learning", "Machine Learning", "মেশিন লার্নিং ও এআই মডেল",
      listOf("ml", "ai model", "llm", "huggingface", "neural", "এআই", "মডেল", "মেশিন লার্নিং"),
      api("hf_hub", "Hugging Face Public Model Hub", "machine_learning", "https://huggingface.co/api", LxrApiAuthType.NONE, "ওপেন সোর্স এআই মডেল ও ডেটাসেট সার্চ", true),
      api("replicate_ref", "Replicate Inference", "machine_learning", "https://api.replicate.com/v1", LxrApiAuthType.API_KEY, "ক্লাউড AI রানার"),
    ),
    cat(
      30, "music", "Music", "সঙ্গীত, লিরিক্স ও অ্যালবাম",
      listOf("music", "song", "album", "artist", "lyrics", "গান", "সঙ্গীত", "শিল্পী"),
      api("musicbrainz", "MusicBrainz Open Encyclopedia", "music", "https://musicbrainz.org/ws/2", LxrApiAuthType.NONE, "গানের অ্যালবাম ও শিল্পী তথ্য", true),
      api("itunes_search", "Apple iTunes Public Search", "music", "https://itunes.apple.com", LxrApiAuthType.NONE, "গান, পডকাস্ট ও প্রিভিউ খোঁজা", true),
    ),
    cat(
      31, "news", "News", "সংবাদ ও সাম্প্রতিক খবর",
      listOf("news", "breaking", "headline", "rss", "সংবাদ", "খবর", "আপডেট"),
      api("hn_algolia", "Hacker News / Tech Feed", "news", "https://hn.algolia.com/api/v1", LxrApiAuthType.NONE, "গ্লোবাল টেক ও AI সংবাদ", true),
      api("gdelt_doc", "GDELT Global News Engine", "news", "https://api.gdeltproject.org/api/v2", LxrApiAuthType.NONE, "বিশ্ব সংবাদ সার্চ (ফ্রি, কী ছাড়া)", true),
    ),
    cat(
      32, "open_data", "Open Data", "ওপেন ডেটা ও উইকিডাটা",
      listOf("wikidata", "wikipedia", "open data", "encyclopedia", "উইকি", "তথ্য", "ইতিহাস"),
      api("wikidata", "Wikidata Structured Knowledge", "open_data", "https://www.wikidata.org/w/api.php", LxrApiAuthType.NONE, "স্ট্রাকচার্ড এনটিটি ও ফ্যাক্ট ডেটাবেস", true),
      api("wikipedia_bn", "Bangla & English Wikipedia", "open_data", "https://bn.wikipedia.org/api/rest_v1", LxrApiAuthType.NONE, "বাংলা ও ইংরেজি বিশ্বকোষ", true),
    ),
    cat(
      33, "open_source", "Open Source Projects", "ওপেন সোর্স প্রজেক্টস ও লাইব্রেরি",
      listOf("open source", "github", "repo", "android project", "template", "ওপেন সোর্স", "গিটহাব", "রিপো"),
      api("github_search", "GitHub Open Source Search", "open_source", "https://api.github.com", LxrApiAuthType.NONE, "গিটহাব ওপেন সোর্স প্রজেক্ট, স্টার ও কোড", true),
      api("gitlab_public", "GitLab Public Projects", "open_source", "https://gitlab.com/api/v4", LxrApiAuthType.NONE, "পাবলিক গিটল্যাব রিপোজিটরি"),
    ),
    cat(
      34, "patent", "Patent", "পেটেন্ট ও উদ্ভাবন",
      listOf("patent", "trademark", "invention", "পেটেন্ট", "উদ্ভাবন"),
      api("uspto_open", "USPTO / PatentsView Open API", "patent", "https://search.patentsview.org/api/v1", LxrApiAuthType.API_KEY, "পেটেন্ট তথ্য"),
      api("epo_ops", "European Patent Office OPS", "patent", "https://ops.epo.org/3.2", LxrApiAuthType.OAUTH, "আন্তর্জাতিক পেটেন্ট সার্চ"),
    ),
    cat(
      35, "personality", "Personality", "অনুপ্রেরণা ও ব্যক্তিত্ব উক্তি",
      listOf("quote", "advice", "motivation", "personality", "উক্তি", "অনুপ্রেরণা"),
      api("adviceslip", "Advice Slip API", "personality", "https://api.adviceslip.com", LxrApiAuthType.NONE, "উপদেশ ও ইতিবাচক ভাবনা", true),
      api("quotable_zen", "ZenQuotes Public API", "personality", "https://zenquotes.io/api", LxrApiAuthType.NONE, "মনীষীদের অনুপ্রেরণামূলক উক্তি"),
    ),
    cat(
      36, "phone", "Phone", "ফোন স্পেসিফিকেশন ও ডিভাইস",
      listOf("phone", "device", "imei", "carrier", "android", "মোবাইল", "ফোন"),
      api("numverify_spec", "Phone Number Validation Spec", "phone", "https://apilayer.net/api", LxrApiAuthType.API_KEY, "ফোন নাম্বার ও ক্যারিয়ার তথ্য"),
      api("device_local", "LXR On-Device Android Package/Spec", "phone", "local://android/package-manager", LxrApiAuthType.NONE, "ফোনের নিজস্ব অ্যাপ ও হার্ডওয়্যার ডেটা", true),
    ),
    cat(
      37, "photography", "Photography", "ফটোগ্রাফি ও স্টক ছবি",
      listOf("photo", "image", "wallpaper", "stock photo", "ছবি", "ফটো"),
      api("wikimedia_commons", "Wikimedia Commons Media", "photography", "https://commons.wikimedia.org/w/api.php", LxrApiAuthType.NONE, "কপিরাইট-মুক্ত ছবি ও মিডিয়া", true),
      api("picsum", "Lorem Picsum", "photography", "https://picsum.photos", LxrApiAuthType.NONE, "রেফারেন্স ফটো ও সাইজিং"),
    ),
    cat(
      38, "programming", "Programming", "প্রোগ্রামিং ভাষা ও প্যাকেজ",
      listOf("kotlin", "java", "python", "javascript", "programming", "code", "প্রোগ্রামিং", "কটলিন", "পাইথন"),
      api("pypi_json", "PyPI Package Metadata", "programming", "https://pypi.org/pypi", LxrApiAuthType.NONE, "পাইথন প্যাকেজ ভার্সন ও তথ্য", true),
      api("npm_registry", "npm Registry API", "programming", "https://registry.npmjs.org", LxrApiAuthType.NONE, "জাভাস্ক্রিপ্ট/Remotion প্যাকেজ", true),
    ),
    cat(
      39, "science_math", "Science & Math", "বিজ্ঞান, মহাকাশ ও গণিত",
      listOf("science", "space", "nasa", "physics", "math", "planet", "বিজ্ঞান", "মহাকাশ", "গণিত", "গ্রহ"),
      api("newton_math", "Newton Symbolic Math API", "science_math", "https://newton.now.sh/api/v2", LxrApiAuthType.NONE, "বীজগণিত, ক্যালকুলাস ও সমীকরণ সমাধান", true),
      api("nasa_images", "NASA Image & Video Library", "science_math", "https://images-api.nasa.gov", LxrApiAuthType.NONE, "নাসার ফ্রি মহাকাশ ছবি ও ভিডিও", true),
      api("arxiv_open", "arXiv Science Papers", "science_math", "https://export.arxiv.org/api", LxrApiAuthType.NONE, "বৈজ্ঞানিক গবেষণাপত্র"),
    ),
    cat(
      40, "security", "Security", "সাইবার সিকিউরিটি ও OSINT",
      listOf("security", "cve", "vulnerability", "ssl", "dns", "osint", "সিকিউরিটি", "নিরাপত্তা"),
      api("osv_dev", "OSV.dev Vulnerability DB", "security", "https://api.osv.dev/v1", LxrApiAuthType.NONE, "লাইব্রেরি ও ওপেন সোর্স CVE নিরাপত্তা স্ক্যান", true),
      api("crt_sh", "crt.sh SSL Certificate Transparency", "security", "https://crt.sh", LxrApiAuthType.NONE, "ডোমেইন SSL সার্টিফিকেট যাচাই"),
    ),
    cat(
      41, "shopping", "Shopping", "ই-কমার্স ও পণ্য তথ্য",
      listOf("shop", "product", "price", "ecommerce", "শপিং", "পণ্য", "দাম"),
      api("dummyjson_products", "Open Product Catalog API", "shopping", "https://dummyjson.com/products", LxrApiAuthType.NONE, "পণ্য ক্যাটাগরি ও স্ট্রাকচার"),
      api("platzi_store", "Open Store Catalog", "shopping", "https://api.escuelajs.co/api/v1", LxrApiAuthType.NONE, "ই-কমার্স ডেটা স্ট্রাকচার"),
    ),
    cat(
      42, "social", "Social", "সোশ্যাল ও কমিউনিটি ফিড",
      listOf("social", "reddit", "mastodon", "post", "সোশ্যাল", "কমিউনিটি"),
      api("reddit_public", "Reddit Public JSON Feed", "social", "https://www.reddit.com", LxrApiAuthType.NONE, "পাবলিক কমিউনিটি আলোচনা (Read-only)"),
      api("mastodon_public", "Mastodon Public Timeline", "social", "https://mastodon.social/api/v1", LxrApiAuthType.NONE, "ওপেন সোশ্যাল পোস্ট ফিড"),
    ),
    cat(
      43, "sports_fitness", "Sports & Fitness", "খেলাধুলা ও ফিটনেস",
      listOf("cricket", "football", "sports", "match", "fitness", "খেলা", "ক্রিকেট", "ফুটবল"),
      api("thesportsdb", "TheSportsDB Free V1", "sports_fitness", "https://www.thesportsdb.com/api/v1/json/3", LxrApiAuthType.NONE, "ফুটবল/ক্রিকেট টিম ও ম্যাচ তথ্য", true),
      api("wger_fitness", "Wger Open Workout API", "sports_fitness", "https://wger.de/api/v2", LxrApiAuthType.NONE, "ব্যায়াম ও ফিটনেস গাইড"),
    ),
    cat(
      44, "test_data", "Test Data", "টেস্ট ডেটা ও স্যাম্পল প্রোটোটাইপ",
      listOf("mock", "sample json", "placeholder", "test data", "স্যাম্পল ডেটা"),
      api("jsonplaceholder", "JSONPlaceholder", "test_data", "https://jsonplaceholder.typicode.com", LxrApiAuthType.NONE, "API প্রোটোটাইপিং ডেটা"),
      api("randomuser", "RandomUser Schema API", "test_data", "https://randomuser.me/api", LxrApiAuthType.NONE, "টেস্ট ইউজার প্রোফাইল স্কিমা"),
    ),
    cat(
      45, "text_analysis", "Text Analysis", "টেক্সট বিশ্লেষণ ও সমার্থক শব্দ",
      listOf("synonym", "rhyme", "nlp", "text analysis", "sentiment", "সমার্থক", "ছন্দ", "বিশ্লেষণ"),
      api("datamuse", "Datamuse Word & Rhyme Engine", "text_analysis", "https://api.datamuse.com", LxrApiAuthType.NONE, "সমার্থক শব্দ, ছন্দ ও ভাষা বিশ্লেষণ", true),
      api("languagetool", "LanguageTool Grammar Check", "text_analysis", "https://api.languagetool.org/v2", LxrApiAuthType.NONE, "বানান ও ব্যাকরণ যাচাই"),
    ),
    cat(
      46, "tracking", "Tracking", "পার্সেল, আইপি ও জিও ট্র্যাকিং",
      listOf("ip", "trace", "tracking", "network", "আইপি", "ট্র্যাকিং"),
      api("ipwhois", "IPWhois Public Lookup", "tracking", "https://ipwho.is", LxrApiAuthType.NONE, "পাবলিক IP ও নেটওয়ার্ক ASN তথ্য", true),
      api("ipapi_co", "ipapi.co Geo Lookup", "tracking", "https://ipapi.co", LxrApiAuthType.NONE, "পাবলিক IP লোকেশন"),
    ),
    cat(
      47, "transportation", "Transportation", "পরিবহন, ফ্লাইট ও ট্রানজিট",
      listOf("flight", "train", "bus", "transport", "airport", "ফ্লাইট", "ট্রেন", "বিমান", "পরিবহন"),
      api("opensky", "OpenSky Network Live Aircraft", "transportation", "https://opensky-network.org/api", LxrApiAuthType.NONE, "লাইভ ফ্লাইট ট্র্যাকিং"),
      api("citybik", "CityBikes Global Networks", "transportation", "https://api.citybik.es/v2", LxrApiAuthType.NONE, "শহরভিত্তিক ট্রানজিট নেটওয়ার্ক"),
    ),
    cat(
      48, "url_shorteners", "URL Shorteners", "লিংক শর্টেনার",
      listOf("shorten", "short url", "link", "শর্ট লিংক"),
      api("is_gd", "is.gd URL Shortener", "url_shorteners", "https://is.gd", LxrApiAuthType.NONE, "ফ্রি শর্ট URL তৈরি (JSON)"),
      api("cleanuri", "CleanURI", "url_shorteners", "https://cleanuri.com/api/v1", LxrApiAuthType.NONE, "ক্লিন লিংক শর্টেনার"),
    ),
    cat(
      49, "vehicle", "Vehicle", "যানবাহন ও গাড়ির স্পেসিফিকেশন",
      listOf("car", "vehicle", "vin", "bike", "motorcycle", "গাড়ি", "বাইক", "যানবাহন"),
      api("nhtsa_vpic", "NHTSA vPIC Vehicle Database", "vehicle", "https://vpic.nhtsa.dot.gov/api/vehicles", LxrApiAuthType.NONE, "গাড়ির মেক/মডেল/বিস্তারিত", true),
      api("carapi_open", "CarQuery Open Vehicle Spec", "vehicle", "https://www.carqueryapi.com/api/0.3", LxrApiAuthType.NONE, "গাড়ির মডেল ডেটা"),
    ),
    cat(
      50, "video", "Video", "ভিডিও, ইউটিউব ও স্ট্রিমিং",
      listOf("youtube", "video", "thumbnail", "seo", "stream", "ভিডিও", "ইউটিউব", "থাম্বনেইল"),
      api("youtube_oembed", "YouTube Public oEmbed API", "video", "https://www.youtube.com/oembed", LxrApiAuthType.NONE, "ইউটিউব ভিডিও মেটাডেটা ও থাম্বনেইল (কী ছাড়া)", true),
      api("internet_archive_vid", "Internet Archive Open Video", "video", "https://archive.org", LxrApiAuthType.NONE, "পাবলিক ডোমেইন ভিডিও স্টোরেজ", true),
    ),
    cat(
      51, "weather", "Weather", "আবহাওয়া ও তাপমাত্রা",
      listOf("weather", "temperature", "rain", "forecast", "climate", "আবহাওয়া", "বৃষ্টি", "তাপমাত্রা", "আজকের আবহাওয়া"),
      api("open_meteo", "Open-Meteo Forecast API", "weather", "https://api.open-meteo.com/v1", LxrApiAuthType.NONE, "লাইভ আবহাওয়া, তাপমাত্রা ও ৭ দিনের পূর্বাভাস (কী ছাড়া)", true),
      api("wttr_in", "wttr.in Weather JSON", "weather", "https://wttr.in", LxrApiAuthType.NONE, "দ্রুত শহরভিত্তিক আবহাওয়া"),
    ),
  )

  private fun cat(
    index: Int,
    id: String,
    titleEn: String,
    titleBn: String,
    keywords: List<String>,
    vararg apis: PublicApiEntry,
  ) = PublicApiCategorySpec(
    index = index,
    id = id,
    titleEn = titleEn,
    titleBn = titleBn,
    keywords = keywords,
    apis = apis.toList(),
  )

  private fun api(
    id: String,
    name: String,
    categoryId: String,
    baseUrl: String,
    authType: LxrApiAuthType,
    summaryBn: String,
    isLiveExecutable: Boolean = false,
  ) = PublicApiEntry(
    id = id,
    name = name,
    categoryId = categoryId,
    baseUrl = baseUrl,
    authType = authType,
    summaryBn = summaryBn,
    isLiveExecutable = isLiveExecutable,
  )

  fun findCategory(idOrName: String): PublicApiCategorySpec? {
    val q = idOrName.trim().lowercase()
    if (q.isBlank()) return null
    return ALL_51_CATEGORIES.firstOrNull {
      it.id.equals(q, ignoreCase = true) ||
        it.titleEn.equals(q, ignoreCase = true) ||
        it.titleBn.contains(q, ignoreCase = true)
    } ?: ALL_51_CATEGORIES.firstOrNull { cat ->
      cat.keywords.any { kw -> q.contains(kw.lowercase()) || kw.lowercase().contains(q) }
    }
  }

  /**
   * Selects relevant category + ranks APIs with **Free API Priority** (NONE before API_KEY/OAUTH,
   * live-executable + HTTPS/CORS prioritized).
   */
  fun selectRelevantApis(
    query: String,
    preferredCategory: String = "",
    allowKeyed: Boolean = false,
    maxResults: Int = 5,
  ): Pair<PublicApiCategorySpec, List<PublicApiEntry>> {
    val normalized = query.trim().lowercase()
    val chosenCategory =
      findCategory(preferredCategory)
        ?: scoreBestCategory(normalized)

    val pool = chosenCategory.apis
      .filter { allowKeyed || it.authType == LxrApiAuthType.NONE }
      .ifEmpty { chosenCategory.apis }
      .sortedWith(
        compareBy<PublicApiEntry> { it.authType.priorityWeight }
          .thenByDescending { it.isLiveExecutable }
          .thenByDescending { it.httpsSupported }
          .thenByDescending { it.corsSupported }
      )
      .take(maxResults.coerceAtLeast(1))

    return chosenCategory to pool
  }

  private fun scoreBestCategory(normalizedQuery: String): PublicApiCategorySpec {
    if (normalizedQuery.isBlank()) {
      return ALL_51_CATEGORIES.first { it.id == "open_data" }
    }
    var bestCat = ALL_51_CATEGORIES.first { it.id == "open_data" }
    var bestScore = 0
    for (cat in ALL_51_CATEGORIES) {
      var score = 0
      if (normalizedQuery.contains(cat.titleEn.lowercase())) score += 8
      if (normalizedQuery.contains(cat.id.replace("_", " "))) score += 6
      for (kw in cat.keywords) {
        if (normalizedQuery.contains(kw.lowercase())) {
          score += if (kw.length >= 5) 5 else 3
        }
      }
      if (score > bestScore) {
        bestScore = score
        bestCat = cat
      }
    }
    return bestCat
  }

  fun buildRegistrySummaryForCapabilityReport(): String = buildString {
    val freeCount = ALL_51_CATEGORIES.sumOf { cat -> cat.apis.count { it.authType == LxrApiAuthType.NONE } }
    val liveCount = ALL_51_CATEGORIES.sumOf { cat -> cat.apis.count { it.isLiveExecutable } }
    appendLine("• ৫১-ক্যাটাগরি Public API Brain Registry: ${ALL_51_CATEGORIES.size}টি ক্যাটাগরি, Free No-Auth অগ্রাধিকার API=$freeCount, সরাসরি সক্রিয় Endpoint=$liveCount")
    appendLine("• ৪-স্তর আর্কিটেকচার: Tier-1 Phone Operator -> Tier-2 15-Agent + Critical Network -> Tier-3 Universal API & Download Organizer -> Tier-4 Creation Engine")
  }.trimEnd()
}

object LxrUniversalApiClient {

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build()
  }

  private fun getBody(url: String): Result<String> = runCatching {
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", "LXR-AI-Brain/2.51.0 (https://github.com/public-apis/public-apis)")
      .header("Accept", "application/json")
      .build()
    httpClient.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) {
        error("HTTP ${resp.code}: ${resp.message}")
      }
      resp.body?.string()?.takeIf { it.isNotBlank() } ?: error("Empty HTTP response body")
    }
  }

  private fun enc(raw: String): String = URLEncoder.encode(raw.trim(), "UTF-8")

  fun executeQuery(
    query: String,
    preferredCategory: String = "",
    allowKeyed: Boolean = false,
  ): PublicApiExecutionResult {
    val startMs = System.currentTimeMillis()
    val cleanQuery = query.trim()
    val (category, apis) = LxrPublicApiBrainRegistry.selectRelevantApis(
      query = cleanQuery,
      preferredCategory = preferredCategory,
      allowKeyed = allowKeyed,
    )
    val primaryApi = apis.firstOrNull()
    val agentsUsed = LxrCriticalNetworkEngine.selectAgentCodesForPrompt(cleanQuery).map { it.name }

    if (cleanQuery.isBlank()) {
      return PublicApiExecutionResult(
        status = "FAILED",
        query = query,
        selectedCategory = category,
        selectedApi = primaryApi,
        fallbackApisConsidered = apis.drop(1).map { it.name },
        summaryBn = "কোনো সার্চ প্রশ্ন বা টপিক দেওয়া হয়নি।",
        latencyMs = System.currentTimeMillis() - startMs,
        usedCriticalAgents = agentsUsed,
      )
    }

    val liveOutcome = runCatching {
      when (category.id) {
        "weather", "environment" -> queryOpenMeteoWeather(cleanQuery, category, primaryApi)
        "currency_exchange" -> queryFrankfurterFx(cleanQuery, category, primaryApi)
        "dictionaries" -> queryFreeDictionary(cleanQuery, category, primaryApi)
        "geocoding" -> queryRestCountriesOrGeo(cleanQuery, category, primaryApi)
        "open_source", "development" -> queryGitHubRepositories(cleanQuery, category, primaryApi)
        "books" ->
          if (cleanQuery.lowercase().let { it.contains("quran") || it.contains("কুরআন") || it.contains("surah") || it.contains("সূরা") }) {
            queryQuranCloud(cleanQuery, category, primaryApi)
          } else {
            queryOpenLibraryOrGutendex(cleanQuery, category, primaryApi)
          }
        "anime" -> queryJikanAnime(cleanQuery, category, primaryApi)
        "text_analysis" -> queryDatamuseWords(cleanQuery, category, primaryApi)
        else -> queryWikipediaAndWikidata(cleanQuery, category, primaryApi)
      }
    }

    return liveOutcome.getOrElse { err ->
      PublicApiExecutionResult(
        status = "FAILED",
        query = cleanQuery,
        selectedCategory = category,
        selectedApi = primaryApi,
        fallbackApisConsidered = apis.drop(1).map { it.name },
        summaryBn = "সতর্কতা [${category.titleEn}]: নেটওয়ার্ক বা ফ্রি API সার্ভার থেকে তথ্য পাওয়া যায়নি (${err.message ?: "unknown error"})। কোনো ভুয়া উত্তর দেওয়া হলো না।",
        latencyMs = System.currentTimeMillis() - startMs,
        usedCriticalAgents = agentsUsed,
      )
    }.copy(
      fallbackApisConsidered = apis.drop(1).map { it.name },
      latencyMs = System.currentTimeMillis() - startMs,
      usedCriticalAgents = agentsUsed,
    )
  }

  /**
   * Dedicated GitHub Open-Source Search used by both Brain AND "Apps Create" Studio.
   */
  fun searchGitHubOpenSource(
    query: String,
    languageFilter: String = "Kotlin",
    limit: Int = 5,
  ): Result<List<GitHubRepoResult>> {
    val clean = query.trim().ifBlank { "android jetpack compose" }
    val qParam = buildString {
      append(clean)
      if (languageFilter.isNotBlank() && !clean.contains("language:", ignoreCase = true)) {
        append(" language:")
        append(languageFilter.trim())
      }
    }
    val url = "https://api.github.com/search/repositories?q=${enc(qParam)}&sort=stars&order=desc&per_page=${limit.coerceIn(1, 10)}"
    return getBody(url).map { json -> parseGitHubReposJson(json) }
  }

  fun parseGitHubReposJson(rawJson: String): List<GitHubRepoResult> {
    val root = JSONObject(rawJson)
    val items = root.optJSONArray("items") ?: JSONArray()
    return buildList {
      for (i in 0 until items.length()) {
        val o = items.optJSONObject(i) ?: continue
        val fullName = o.optString("full_name")
        val license = o.optJSONObject("license")?.optString("spdx_id").orEmpty().ifBlank { "Unknown" }
        val lang = o.optString("language").ifBlank { "Kotlin" }
        val stars = o.optInt("stargazers_count", 0)
        val desc = o.optString("description").ifBlank { "Open-source project repository" }
        val htmlUrl = o.optString("html_url")
        val artifactId = fullName.substringAfter('/').lowercase().replace(Regex("[^a-z0-9-]"), "-")
        val owner = fullName.substringBefore('/').lowercase().replace(Regex("[^a-z0-9.]"), "")
        val gradleHint = "// Check repository README before adding: implementation(\"com.github.$owner:$artifactId:LATEST\")"
        add(
          GitHubRepoResult(
            fullName = fullName,
            description = desc,
            htmlUrl = htmlUrl,
            stars = stars,
            language = lang,
            licenseName = license,
            gradleHint = gradleHint,
          )
        )
      }
    }
  }

  private fun queryOpenMeteoWeather(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val cityToken = query
      .replace(Regex("(?i)weather|forecast|temperature|today|in|আবহাওয়া|আজকের|তাপমাত্রা|বৃষ্টি"), " ")
      .trim()
      .ifBlank { "Dhaka" }
    val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${enc(cityToken)}&count=1&language=en&format=json"
    val geoBody = getBody(geoUrl).getOrThrow()
    val geoObj = JSONObject(geoBody).optJSONArray("results")?.optJSONObject(0)
      ?: error("শহর '$cityToken' পাওয়া যায়নি")
    val lat = geoObj.getDouble("latitude")
    val lon = geoObj.getDouble("longitude")
    val resolvedName = listOfNotNull(
      geoObj.optString("name").takeIf { it.isNotBlank() },
      geoObj.optString("country").takeIf { it.isNotBlank() },
    ).joinToString(", ")

    val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code"
    val forecastBody = getBody(forecastUrl).getOrThrow()
    val summary = parseOpenMeteoJson(forecastBody, resolvedName.ifBlank { cityToken })
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(geoUrl, forecastUrl),
      rawExcerpt = forecastBody.take(400),
    )
  }

  fun parseOpenMeteoJson(rawJson: String, locationLabel: String): String {
    val root = JSONObject(rawJson)
    val cur = root.optJSONObject("current") ?: error("Open-Meteo 'current' block missing")
    val temp = cur.optDouble("temperature_2m", Double.NaN)
    val humidity = cur.optInt("relative_humidity_2m", -1)
    val wind = cur.optDouble("wind_speed_10m", Double.NaN)
    return buildString {
      append("Open-Meteo লাইভ আবহাওয়া ($locationLabel): ")
      if (!temp.isNaN()) append("তাপমাত্রা ${temp}°C")
      if (humidity >= 0) append(", আর্দ্রতা ${humidity}%")
      if (!wind.isNaN()) append(", বাতাস ${wind} km/h")
    }
  }

  private fun queryFrankfurterFx(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val codes = Regex("\\b[A-Z]{3}\\b").findAll(query.uppercase()).map { it.value }.toList()
    val base = codes.firstOrNull() ?: "USD"
    val targets = codes.drop(1).ifEmpty { listOf("EUR", "GBP", "INR") }.joinToString(",")
    val url = "https://api.frankfurter.app/latest?from=$base&to=$targets"
    val body = getBody(url).getOrThrow()
    val summary = parseFrankfurterJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseFrankfurterJson(rawJson: String): String {
    val root = JSONObject(rawJson)
    val base = root.optString("base", "USD")
    val date = root.optString("date", "")
    val rates = root.optJSONObject("rates") ?: error("FX rates object missing")
    val pairs = buildList {
      val keys = rates.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        add("$k=${rates.optDouble(k)}")
      }
    }
    return "Frankfurter লাইভ FX রেট (1 $base • $date): ${pairs.joinToString(", ")}"
  }

  private fun queryFreeDictionary(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val word = Regex("[A-Za-z]{2,}").findAll(query)
      .map { it.value }
      .firstOrNull { it.lowercase() !in setOf("meaning", "define", "definition", "word", "what", "is") }
      ?: error("ইংরেজি শব্দ পাওয়া যায়নি")
    val url = "https://api.dictionaryapi.dev/api/v2/entries/en/${enc(word)}"
    val body = getBody(url).getOrThrow()
    val summary = parseFreeDictionaryJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseFreeDictionaryJson(rawJson: String): String {
    val arr = JSONArray(rawJson)
    val first = arr.optJSONObject(0) ?: error("Dictionary entry empty")
    val word = first.optString("word")
    val phonetic = first.optString("phonetic")
    val def = first.optJSONArray("meanings")
      ?.optJSONObject(0)
      ?.optJSONArray("definitions")
      ?.optJSONObject(0)
      ?.optString("definition")
      .orEmpty()
    return "Free Dictionary [$word $phonetic]: $def".trim()
  }

  private fun queryRestCountriesOrGeo(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val country = query
      .replace(Regex("(?i)country|capital|flag|population|info|দেশ|রাজধানী|সম্পর্কে"), " ")
      .trim()
      .ifBlank { "Bangladesh" }
    val url = "https://restcountries.com/v3.1/name/${enc(country)}"
    val body = getBody(url).getOrThrow()
    val summary = parseRestCountriesJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseRestCountriesJson(rawJson: String): String {
    val arr = JSONArray(rawJson)
    val c = arr.optJSONObject(0) ?: error("Country record missing")
    val commonName = c.optJSONObject("name")?.optString("common").orEmpty()
    val capital = c.optJSONArray("capital")?.optString(0).orEmpty()
    val region = c.optString("region")
    val pop = c.optLong("population", 0L)
    return "REST Countries [$commonName]: রাজধানী=$capital, অঞ্চল=$region, জনসংখ্যা=$pop"
  }

  private fun queryGitHubRepositories(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val repos = searchGitHubOpenSource(query, languageFilter = "", limit = 4).getOrThrow()
    val summary = if (repos.isEmpty()) {
      "GitHub-এ '$query' নিয়ে কোনো পাবলিক রিপো পাওয়া যায়নি।"
    } else {
      repos.joinToString("\n") { "• ${it.fullName} (★${it.stars}, ${it.language}, ${it.licenseName}): ${it.description.take(90)}" }
    }
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = repos.map { it.htmlUrl },
      rawExcerpt = summary.take(400),
    )
  }

  private fun queryOpenLibraryOrGutendex(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val cleanTitle = query.replace(Regex("(?i)book|author|বই|লেখক"), " ").trim().ifBlank { query }
    val url = "https://openlibrary.org/search.json?q=${enc(cleanTitle)}&limit=3"
    val body = getBody(url).getOrThrow()
    val summary = parseOpenLibraryJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseOpenLibraryJson(rawJson: String): String {
    val root = JSONObject(rawJson)
    val docs = root.optJSONArray("docs") ?: JSONArray()
    if (docs.length() == 0) return "Open Library-তে কোনো বই পাওয়া যায়নি।"
    return buildList {
      for (i in 0 until minOf(3, docs.length())) {
        val d = docs.optJSONObject(i) ?: continue
        val t = d.optString("title")
        val author = d.optJSONArray("author_name")?.optString(0).orEmpty()
        val year = d.optInt("first_publish_year", 0)
        add("• $t (${author.ifBlank { "অজানা লেখক" }}, $year)")
      }
    }.joinToString("\n")
  }

  private fun queryQuranCloud(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val surahNum = Regex("\\d+").find(query)?.value?.toIntOrNull()?.coerceIn(1, 114) ?: 1
    val url = "https://api.alquran.cloud/v1/surah/$surahNum/en.asad"
    val body = getBody(url).getOrThrow()
    val summary = parseQuranCloudJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseQuranCloudJson(rawJson: String): String {
    val data = JSONObject(rawJson).optJSONObject("data") ?: error("Quran data missing")
    val name = data.optString("englishName")
    val ayahs = data.optJSONArray("ayahs") ?: JSONArray()
    val first = ayahs.optJSONObject(0)?.optString("text").orEmpty()
    return "AlQuran Cloud [$name • মোট আয়াত: ${ayahs.length()}]: $first"
  }

  private fun queryJikanAnime(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val clean = query.replace(Regex("(?i)anime|manga|অ্যানিমে"), " ").trim().ifBlank { "Naruto" }
    val url = "https://api.jikan.moe/v4/anime?q=${enc(clean)}&limit=3"
    val body = getBody(url).getOrThrow()
    val summary = parseJikanJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseJikanJson(rawJson: String): String {
    val data = JSONObject(rawJson).optJSONArray("data") ?: JSONArray()
    if (data.length() == 0) return "Jikan API-তে কোনো অ্যানিমে ফলাফল পাওয়া যায়নি।"
    return buildList {
      for (i in 0 until minOf(3, data.length())) {
        val o = data.optJSONObject(i) ?: continue
        add("• ${o.optString("title")} (Score: ${o.optDouble("score", 0.0)}, Episodes: ${o.optInt("episodes", 0)})")
      }
    }.joinToString("\n")
  }

  private fun queryDatamuseWords(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val word = Regex("[A-Za-z]{2,}").find(query)?.value ?: "smart"
    val url = "https://api.datamuse.com/words?ml=${enc(word)}&max=6"
    val body = getBody(url).getOrThrow()
    val summary = parseDatamuseJson(body, word)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(url),
      rawExcerpt = body.take(400),
    )
  }

  fun parseDatamuseJson(rawJson: String, seedWord: String): String {
    val arr = JSONArray(rawJson)
    val words = buildList {
      for (i in 0 until minOf(6, arr.length())) {
        add(arr.optJSONObject(i)?.optString("word").orEmpty())
      }
    }.filter { it.isNotBlank() }
    return "Datamuse সমার্থক ও সম্পর্কিত শব্দ ($seedWord): ${words.joinToString(", ")}"
  }

  private fun queryWikipediaAndWikidata(
    query: String,
    category: PublicApiCategorySpec,
    api: PublicApiEntry?,
  ): PublicApiExecutionResult {
    val isBn = query.any { it in '\u0980'..'\u09FF' }
    val lang = if (isBn) "bn" else "en"
    val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=opensearch&search=${enc(query)}&limit=1&namespace=0&format=json"
    val searchArr = JSONArray(getBody(searchUrl).getOrThrow())
    val title = searchArr.optJSONArray(1)?.optString(0).orEmpty().ifBlank { query }
    val summaryUrl = "https://$lang.wikipedia.org/api/rest_v1/page/summary/${enc(title.replace(' ', '_'))}"
    val body = getBody(summaryUrl).getOrThrow()
    val summary = parseWikipediaJson(body)
    return PublicApiExecutionResult(
      status = "PASS",
      query = query,
      selectedCategory = category,
      selectedApi = api,
      summaryBn = summary,
      sourceUrls = listOf(summaryUrl),
      rawExcerpt = body.take(400),
    )
  }

  fun parseWikipediaJson(rawJson: String): String {
    val root = JSONObject(rawJson)
    val title = root.optString("title")
    val extract = root.optString("extract")
    return if (extract.isNotBlank()) "Wikipedia [$title]: $extract" else "Wikipedia: $title"
  }
}
