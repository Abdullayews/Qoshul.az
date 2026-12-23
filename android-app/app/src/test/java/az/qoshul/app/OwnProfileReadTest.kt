package az.qoshul.app

import az.qoshul.app.core.backend.SupabaseReader
import com.sun.net.httpserver.HttpServer
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

/**
 * "My profile" must be the row of the signed-in user. The read policy of
 * `profiles` also returns the rows of other visible people, so taking the
 * first row of the answer showed another user's name, photo and details as
 * the own profile. A local server answers with another user's row first; the
 * request has to name the id of the signed-in user.
 */
class OwnProfileReadTest {
    private lateinit var server: HttpServer
    private val requests = mutableListOf<String>()
    private val ownId = "22222222-0000-4000-8000-000000000002"
    private val otherId = "11111111-0000-4000-8000-000000000001"

    @Before
    fun startServer() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val query = exchange.requestURI.rawQuery ?: ""
            requests += "$path?$query"
            val body = when {
                // real server behaviour: with the id filter only the own row comes back
                path.endsWith("/profiles") && query.contains("id=eq.$ownId") ->
                    """[{"id":"$ownId","first_name":"Own","last_name":"Name","photo_urls":["own.jpg"]}]"""
                // without the filter the answer also contains other people's rows
                path.endsWith("/profiles") ->
                    """[{"id":"$otherId","first_name":"Other","last_name":"User","photo_urls":[]},
                        {"id":"$ownId","first_name":"Own","last_name":"Name","photo_urls":["own.jpg"]}]"""
                else -> "[]"
            }.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
    }

    @After
    fun stopServer() {
        server.stop(0)
    }

    @Test
    fun `the own profile is the row of the signed-in user`() = runBlocking {
        val client = createSupabaseClient("http://127.0.0.1:${server.address.port}", "public-key-of-the-test") {
            install(Postgrest)
        }

        val profile = SupabaseReader.readOwnProfile(client, ownId)

        assertEquals(ownId, profile?.id)
        assertEquals("Own", profile?.firstName)
        assertEquals("own.jpg", profile?.avatar)
        val request = requests.first { it.startsWith("/rest/v1/profiles?") }
        assertTrue(request, request.contains("id=eq.$ownId"))
    }
}
