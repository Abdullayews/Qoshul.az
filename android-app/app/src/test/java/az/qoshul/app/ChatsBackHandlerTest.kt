@file:Suppress("DEPRECATION")

package az.qoshul.app



import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.features.chats.ChatsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * U1.1 (UI-03) regressiya testi — audit 2026-11-07:
 * "Açıq çatda sistem GERİ tətbiqi bağlayır (BackHandler yoxdur)".
 *
 * Gözlənti: açıq söhbətdə sistem GERİ söhbəti BAĞAYIR (activity YAŞAYIR),
 * ikinci GERİ (siyahıda) isə adi Android davranışıdır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChatsBackHandlerTest {

    @get:Rule
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun newEngine(): EngineGraph {
        val engine = EngineGraph(dataSource = az.qoshul.app.core.data.FakeQoshulDataSource, scope = CoroutineScope(Dispatchers.Unconfined))
        engine.auth.signIn()
        return engine
    }

    /**
     * D-176: keçmişdə konstruktor-da hardcoded ("p2" to "accepted") seed var
     * idi (demo qalığı). Artıq dostluq SERVERDƏN gəlir — UI testləri bu
     * helper ilə server state-i simulyasiya edir (applyServerData).
     */
    private fun seedServerState(engine: EngineGraph) {
        engine.sync.applyServerData(
            az.qoshul.app.core.backend.SupabaseReader.ServerData(
                events = az.qoshul.app.core.data.FakeQoshulDataSource.events,
                people = az.qoshul.app.core.data.FakeQoshulDataSource.people,
                offers = az.qoshul.app.core.data.FakeQoshulDataSource.offers,
                partners = az.qoshul.app.core.data.FakeQoshulDataSource.partners,
                joinedEventIds = setOf("e1"),
                friendships = mapOf("p2" to "accepted"),
                friendMessagePeople = az.qoshul.app.core.data.FakeQoshulDataSource.initialFriendMessages,
                eventMessages = az.qoshul.app.core.data.FakeQoshulDataSource.initialEventMessages,
                venueXp = az.qoshul.app.core.data.FakeQoshulDataSource.initialVenueXp(),
            ),
        )
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(60)
        compose.waitForIdle()
    }

    @Test
    fun `aciq sobhesde sistem geri sobheti baglayir teleq yox`() {
        val engine = newEngine()
        seedServerState(engine) // D-176: dostluq serverdən
        val friend = engine.people.acceptedFriends.firstOrNull()
        check(friend != null) { "demo data: dost tapılmadı" }
        // Loop 31: çat V2 — otaq engine state (openConversation) ilə açılır
        engine.chat.openDmWith(friend.id, friend.firstName)
        // ChatRoom marker: mesaj input placeholder-i
        val openMarker = "Mesaj yaz..."
        compose.setContent { QoshulTheme { ChatsScreen(engine.people, engine.chat, engine.ecosystem, engine.sync) } }
        settle()
        compose.onNodeWithText(openMarker).assertExists()

        // Sistem GERİ (BackHandler işə düşməli — otaq qapanır)
        compose.activity.onBackPressedDispatcher.onBackPressed()
        compose.waitForIdle()

        // ChatRoom BAĞLANDI, activity YAŞAYIR (app bağlanmır)
        compose.onNodeWithText(openMarker).assertDoesNotExist()
        assertFalse("back açıq çatda app-i bağlamamalıdır", compose.activity.isFinishing)
    }
}

