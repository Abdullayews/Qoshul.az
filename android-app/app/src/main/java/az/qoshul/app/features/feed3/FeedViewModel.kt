package az.qoshul.app.features.feed3

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import az.qoshul.app.core.v3.FeedRepository
import az.qoshul.app.core.v3.V3Graph
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * V3 AXIN ViewModel (docs/V3_ARCHITECTURE.md §A):
 * UI heç bir suspend çağırış etmir — yalnız state oxuyur, event göndərir.
 * Sonsuz scroll: [FeedRepository.PAGE_TRIGGER] element qalanda loadNext().
 */
class FeedViewModel : ViewModel() {

    private val repo: FeedRepository = V3Graph.repo

    /** UI vəziyyəti — repository-dən avtomatik yayılır (10s hot). */
    val state: StateFlow<FeedRepository.FeedState> = repo.state
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(10_000), FeedRepository.FeedState())

    init {
        viewModelScope.launch { repo.bootstrap() }
    }

    fun refresh() = viewModelScope.launch { repo.refresh() }

    fun loadNext() = viewModelScope.launch { repo.loadNext() }

    fun toggleLike(postId: String) = viewModelScope.launch { repo.toggleLike(postId) }

    fun toggleBookmark(postId: String) = viewModelScope.launch { repo.toggleBookmark(postId) }

    fun createPost(content: String, onDone: (Boolean) -> Unit) =
        viewModelScope.launch { onDone(repo.createPost(content)) }

    fun markStoryViewed(snapId: String) = viewModelScope.launch { repo.markStoryViewed(snapId) }
}
