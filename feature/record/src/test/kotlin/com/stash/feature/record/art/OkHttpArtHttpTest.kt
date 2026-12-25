package com.stash.feature.record.art

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

class OkHttpArtHttpTest {
    @Test fun `a cover search goes out under the app's own name`() = runTest {
        var asked: Request? = null
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            asked = chain.request()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body("{}".toResponseBody()).build()
        }.build()

        val reply = OkHttpArtHttp(client, "AincradMusic/0.1.5 (https://github.com/Luxew/Aincrad-music)")
            .get("https://api.deezer.com/search/album?q=x")

        assertThat(reply).isEqualTo(ArtReply(200, "{}"))
        assertThat(asked!!.header("User-Agent")).isEqualTo("AincradMusic/0.1.5 (https://github.com/Luxew/Aincrad-music)")
    }
}
