package az.qoshul.app.features.feed3

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import az.qoshul.app.core.v3.FeedRepository
import az.qoshul.app.core.v3.V3Graph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * V3 AXIN kontrolleri (docs/V3_ARCHITECTURE.md §A) — UI yalnız bu
 * kontraktı görür; state HEÇ vaxt UI-da yaranmır (birtərəfli axın).
 *
 * İKİ implementasiya var:
 *  • [FeedViewModel] — production (MainActivity): ViewModel + stateIn;
 *  • [FeedControllerAdapter] — ViewModelStoreOwner YOXDURSA (düz
 *    createComposeRule() test mühiti — V0.99 CI dərsi: viewModel()
 *    orada IllegalStateException atır və 34 shell testi düşürdü):
 *    EYNİ repository-yə rememberCoroutineScope bağlayır; vahid
 *    həqiqət mənbəyi (V3Graph.repo) qorunur.
 */
interface FeedController {
    val state: StateFlow<FeedRepository.FeedState>
    fun refresh()
    fun loadNext()
    fun toggleLike(postId: String)
    fun toggleBookmark(postId: String)
    fun createPost(content: String, onDone: (Boolean) -> Unit)
    fun markStoryViewed(snapId: String)
    fun loadComments(postId: String, onDone: (List<az.qoshul.app.core.v3.PostReply>) -> Unit)
    fun sendComment(postId: String, body: String, onDone: (Boolean) -> Unit)
    fun bumpReplyCount(postId: String)
    fun search(query: String, onDone: (az.qoshul.app.core.v3.V3SearchResult) -> Unit)
}

/** Production kontrolleri — ViewModel (MVVM §A). */
class FeedViewModel : ViewModel(), FeedController {

    private val repo: FeedRepository = V3Graph.repo

    override val state: StateFlow<FeedRepository.FeedState> = repo.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), FeedRepository.FeedState())

    init {
        viewModelScope.launch { repo.bootstrap() }
    }

    override fun refresh() {
        viewModelScope.launch { repo.refresh() }
    }

    override fun loadNext() {
        viewModelScope.launch { repo.loadNext() }
    }

    override fun toggleLike(postId: String) {
        viewModelScope.launch { repo.toggleLike(postId) }
    }

    override fun toggleBookmark(postId: String) {
        viewModelScope.launch { repo.toggleBookmark(postId) }
    }

    override fun createPost(content: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(repo.createPost(content)) }
    }

    override fun markStoryViewed(snapId: String) {
        viewModelScope.launch { repo.markStoryViewed(snapId) }
    }

    override fun loadComments(
        postId: String,
        onDone: (List<az.qoshul.app.core.v3.PostReply>) -> Unit,
    ) {
        viewModelScope.launch { onDone(repo.replies(postId)) }
    }

    override fun sendComment(postId: String, body: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(repo.reply(postId, body)) }
    }

    override fun bumpReplyCount(postId: String) = repo.bumpReplyCount(postId)

    override fun search(
        query: String,
        onDone: (az.qoshul.app.core.v3.V3SearchResult) -> Unit,
    ) {
        viewModelScope.launch { onDone(repo.search(query)) }
    }
}

/**
 * Test/plain-rule adapteri — hər çağırışı scope-a yönləndirir;
 * repository eynidir (V3Graph.repo — singleton, vahid həqiqət).
 */
class FeedControllerAdapter(
    private val repo: FeedRepository,
    private val scope: CoroutineScope,
) : FeedController {
    override val state: StateFlow<FeedRepository.FeedState> = repo.state
    override fun refresh() { scope.launch { repo.refresh() } }
    override fun loadNext() { scope.launch { repo.loadNext() } }
    override fun toggleLike(postId: String) { scope.launch { repo.toggleLike(postId) } }
    override fun toggleBookmark(postId: String) { scope.launch { repo.toggleBookmark(postId) } }
    override fun createPost(content: String, onDone: (Boolean) -> Unit) {
        scope.launch { onDone(repo.createPost(content)) }
    }
    override fun markStoryViewed(snapId: String) {
        scope.launch { repo.markStoryViewed(snapId) }
    }

    override fun loadComments(
        postId: String,
        onDone: (List<az.qoshul.app.core.v3.PostReply>) -> Unit,
    ) {
        scope.launch { onDone(repo.replies(postId)) }
    }

    override fun sendComment(postId: String, body: String, onDone: (Boolean) -> Unit) {
        scope.launch { onDone(repo.reply(postId, body)) }
    }

    override fun bumpReplyCount(postId: String) = repo.bumpReplyCount(postId)

    override fun search(
        query: String,
        onDone: (az.qoshul.app.core.v3.V3SearchResult) -> Unit,
    ) {
        scope.launch { onDone(repo.search(query)) }
    }
}
