package com.example

import com.example.data.remote.FocusAiService
import com.example.data.remote.NewsArticle
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FocusAiServiceTest {

    @Test
    fun resolveConfiguredApiKey_ignoresPlaceholdersAndWhitespace() {
        assertEquals("", FocusAiService.resolveConfiguredApiKey(""))
        assertEquals("", FocusAiService.resolveConfiguredApiKey("   "))
        assertEquals("", FocusAiService.resolveConfiguredApiKey("YOUR_GEMINI_API_KEY_HERE"))
        assertEquals("AQ.testKey123", FocusAiService.resolveConfiguredApiKey("  AQ.testKey123  "))
    }

    @Test
    fun candidateEndpointsForKey_prioritizesVertexExpressForAqKeys() {
        val aqEndpoints = FocusAiService.candidateEndpointsForKey("AQ.Ab8SampleKey")
        assertEquals(FocusAiService.ProviderFlavor.VERTEX_EXPRESS, aqEndpoints.first().flavor)
        assertTrue(aqEndpoints.first().unaryUrl().contains("aiplatform.googleapis.com/v1/publishers/google/models/gemini-3.8-flash:generateContent"))

        val aizaEndpoints = FocusAiService.candidateEndpointsForKey("AIzaSySampleKey")
        assertEquals(FocusAiService.ProviderFlavor.AI_STUDIO, aizaEndpoints.first().flavor)
        assertTrue(aizaEndpoints.first().unaryUrl().contains("generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
    }

    @Test
    fun generateBusinessReportStream_failsCleanlyWhenApiKeyMissing() = runTest {
        val service = FocusAiService(apiKeyProvider = { "" })
        var thrown: Throwable? = null
        try {
            service.generateBusinessReportStream("test").toList()
        } catch (t: Throwable) {
            thrown = t
        }
        assertTrue(thrown is IllegalStateException)
        assertTrue(thrown?.message.orEmpty().contains("Secrets"))
    }

    @Test
    fun generateBusinessReportStream_streamsSseAndFallsBackAcrossEndpoints() = runTest {
        val seenUrls = mutableListOf<String>()
        val seenHeaders = mutableListOf<String?>()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                seenUrls += req.url.toString()
                seenHeaders += req.header("x-goog-api-key")

                if (req.url.toString().contains("aiplatform.googleapis.com")) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("""{"error":{"message":"Not enabled on this endpoint"}}""".toResponseBody("application/json".toMediaType()))
                        .build()
                } else {
                    val sse = """
                        data: {"candidates":[{"content":{"parts":[{"text":"আজকের "}]}}]}

                        data: {"candidates":[{"content":{"parts":[{"text":"বিজনেস রিপোর্ট"}]}}]}

                        data: [DONE]
                    """.trimIndent()
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(sse.toResponseBody("text/event-stream".toMediaType()))
                        .build()
                }
            }
            .build()

        val service = FocusAiService(
            apiKeyProvider = { "AQ.SampleKey" },
            httpClient = client
        )

        val chunks = service.generateBusinessReportStream("মোট প্রস্পেক্ট: ৫").toList()
        assertEquals(listOf("আজকের ", "আজকের বিজনেস রিপোর্ট"), chunks)
        assertEquals(2, seenUrls.size)
        assertTrue(seenUrls[0].contains("aiplatform.googleapis.com"))
        assertTrue(seenUrls[1].contains("generativelanguage.googleapis.com"))
        assertTrue(seenHeaders.all { it == "AQ.SampleKey" })
    }

    @Test
    fun translateAndEnrichNews_parsesStructuredBengaliJson() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val innerJson = """{"articles":[{"index":0,"titleBn":"গার্ডিয়ান লাইফের নতুন ডিজিটাল বীমা সেবা","summaryBn":"গার্ডিয়ান লাইফ ইন্স্যুরেন্স গ্রাহকদের জন্য নতুন ডিজিটাল সেবা চালু করেছে। এতে দ্রুত ক্লেইম নিষ্পত্তি সম্ভব হবে। প্রিমিয়াম জমা দেওয়াও সহজ হয়েছে।","categoryBn":"গার্ডিয়ান লাইফ"}]}"""
                val escapedInner = org.json.JSONObject.quote(innerJson)
                val envelope = """{"candidates":[{"content":{"parts":[{"text":$escapedInner}]}}]}"""
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(envelope.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val service = FocusAiService(
            apiKeyProvider = { "AQ.SampleKey" },
            httpClient = client
        )

        val orig = listOf(
            NewsArticle(
                title = "Guardian Life launches digital service",
                link = "https://example.com/1",
                sourceName = "Financial Express",
                publishedAt = "18 Nov 2026",
                summary = "Guardian Life launched a new digital portal.",
                isGuardianRelated = true
            )
        )
        val result = service.translateAndEnrichNews(orig).getOrThrow()
        assertEquals(1, result.size)
        assertEquals("গার্ডিয়ান লাইফের নতুন ডিজিটাল বীমা সেবা", result[0].title)
        assertEquals("গার্ডিয়ান লাইফ", result[0].categoryLabel)
        assertTrue(result[0].summary.contains("ডিজিটাল সেবা"))
    }
}
