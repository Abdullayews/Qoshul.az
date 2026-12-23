package az.qoshul.app.core.engine

import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.core.data.QoshulDataSource
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.data.ServerDataSource
import az.qoshul.app.core.data.dateLabelFor
import az.qoshul.app.core.data.dateLabelToIso
import az.qoshul.app.core.model.ActivityXpResult
import az.qoshul.app.core.model.AppNotification
import az.qoshul.app.core.model.AssistantParse
import az.qoshul.app.core.model.BadgeDef
import az.qoshul.app.core.model.ChatMessage
import az.qoshul.app.core.model.CouponOffer
import az.qoshul.app.core.model.CouponPurchase
import az.qoshul.app.core.model.EventProposal
import az.qoshul.app.core.model.LocalDate
import az.qoshul.app.core.model.MapVisibility
import az.qoshul.app.core.model.NotifType
import az.qoshul.app.core.model.NotificationPrefs
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.model.Person
import az.qoshul.app.core.model.PersonalityResult
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.ReportEntry
import az.qoshul.app.core.model.ImageKey
import az.qoshul.app.core.model.ResvStatus
import az.qoshul.app.core.model.ADMIN_VENUE_ID
import az.qoshul.app.core.model.AdminApplication
import az.qoshul.app.core.model.AdminApplyStatus
import az.qoshul.app.core.model.AdminDeposit
import az.qoshul.app.core.model.AdminOffer
import az.qoshul.app.core.model.AdminReservation
import az.qoshul.app.core.model.AdminResvSource
import az.qoshul.app.core.model.AdminZone
import az.qoshul.app.core.model.AdminZoneStatus
import az.qoshul.app.core.model.AdminZoneType
import az.qoshul.app.core.model.EventModStatus
import az.qoshul.app.core.model.EventSource
import az.qoshul.app.core.model.Tour
import az.qoshul.app.core.model.TourOperator
import az.qoshul.app.core.model.TourStage
import az.qoshul.app.core.model.TourStageKind
import az.qoshul.app.core.model.Reservation
import az.qoshul.app.core.model.SpendError
import az.qoshul.app.core.model.SpendPreview
import az.qoshul.app.core.model.UserCoupon
import az.qoshul.app.core.model.VenueXpAccount
import az.qoshul.app.core.model.XpCardCode
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.ChatConversation
import az.qoshul.app.core.model.ChatMsg
import az.qoshul.app.core.model.MsgState
import az.qoshul.app.core.model.ActivityCategory
import az.qoshul.app.core.model.ActivityEntry
import az.qoshul.app.core.model.ReferralLink
import az.qoshul.app.core.model.PassedPerson
import az.qoshul.app.core.model.AdItem
import az.qoshul.app.core.model.AdPlacement
import az.qoshul.app.core.model.AdsConfig
import az.qoshul.app.core.ads.AdsGate
import az.qoshul.app.core.analytics.Analytics
import az.qoshul.app.core.model.badgeDefs
import az.qoshul.app.core.model.isQuietHours
import az.qoshul.app.core.backend.SyncEvent
import az.qoshul.app.core.backend.SyncSink
import az.qoshul.app.core.safety.Safety
import az.qoshul.app.core.model.parseAssistantEvent
import az.qoshul.app.core.theme.DesignColor
import az.qoshul.app.core.theme.DesignMode
import az.qoshul.app.core.theme.Q
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow


/**
 * LOOP 63: obyekt qrafı (yüngül DI — V3Graph nümunəsi). MainActivity
 * BİR DƏFƏ qurur; ekranlar yalnız LAZIM OLAN dar engine-i alır.
 * Testlər: EngineGraph(dataSource = FakeQoshulDataSource, ...) —
 * AppEngine-in əvəzedicisi (eyni adlı ctor parametrləri).
 */
class EngineGraph(
    val dataSource: az.qoshul.app.core.data.QoshulDataSource = az.qoshul.app.core.data.ServerDataSource,
    internal val scope: kotlinx.coroutines.CoroutineScope? = null,
    internal val clock: () -> java.time.LocalDateTime = { java.time.LocalDateTime.now() },
    internal val syncSink: az.qoshul.app.core.backend.SyncSink? = null,
) {
    internal val core = QoshulCore(dataSource = dataSource, scope = scope, clock = clock, sync = syncSink)

    val auth: AuthEngine = AuthEngine(core)
    val profile: ProfileEngine = ProfileEngine(core)
    val events: EventsEngine = EventsEngine(core)
    val people: PeopleEngine = PeopleEngine(core)
    val chat: ChatEngine = ChatEngine(core)
    val venue: VenueEngine = VenueEngine(core)
    val xp: XpEngine = XpEngine(core)
    val tour: TourEngine = TourEngine(core)
    val admin: AdminEngine = AdminEngine(core)
    val notif: NotificationEngine = NotificationEngine(core)
    val assistant: AssistantEngine = AssistantEngine(core)
    val ecosystem: EcosystemEngine = EcosystemEngine(core)
    val history: HistoryEngine = HistoryEngine(core)
    val referral: ReferralEngine = ReferralEngine(core)
    val ads: AdsEngine = AdsEngine(core)
    val qr: QrEngine = QrEngine(core)
    val sync: SyncEngine = SyncEngine(core)

    val state: kotlinx.coroutines.flow.StateFlow<AppUiState> get() = core.state
    val refreshing: kotlinx.coroutines.flow.StateFlow<Boolean> get() = core.refreshing
    fun now(): java.time.LocalDateTime = core.now()
    fun today(): java.time.LocalDate = core.today()
    fun reportFailure(tag: String, err: Throwable) = core.reportFailure(tag, err)

    init {
        auth.g = this
        profile.g = this
        events.g = this
        people.g = this
        chat.g = this
        venue.g = this
        xp.g = this
        tour.g = this
        admin.g = this
        notif.g = this
        assistant.g = this
        ecosystem.g = this
        history.g = this
        referral.g = this
        ads.g = this
        qr.g = this
        sync.g = this
    }
}
