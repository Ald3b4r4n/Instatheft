package br.com.antoniorafael.instatheft.ui.screens

import android.content.ClipData
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.antoniorafael.instatheft.R
import br.com.antoniorafael.instatheft.InstagramLoginActivity
import br.com.antoniorafael.instatheft.data.DownloadState
import br.com.antoniorafael.instatheft.data.InstagramBrowserImport
import br.com.antoniorafael.instatheft.data.ExtractionException.Reason
import br.com.antoniorafael.instatheft.data.InstagramPost
import br.com.antoniorafael.instatheft.data.InstagramUrl
import br.com.antoniorafael.instatheft.data.MediaItem
import br.com.antoniorafael.instatheft.ui.MainViewModel
import br.com.antoniorafael.instatheft.ui.theme.Brand
import br.com.antoniorafael.instatheft.ui.theme.BrandMark
import br.com.antoniorafael.instatheft.ui.theme.GradientButton
import br.com.antoniorafael.instatheft.ui.theme.GradientText
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(viewModel: MainViewModel) {
    val state by viewModel.home.collectAsStateWithLifecycle()
    var preview by remember(state.post) { mutableStateOf<MediaItem?>(null) }
    val context = LocalContext.current
    val instagramLogin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.onInstagramBrowserMedia(result.data?.getStringExtra(InstagramBrowserImport.EXTRA_MEDIA))
        }
    }
    val instagramTarget = InstagramBrowserImport.targetFor(InstagramUrl.parse(state.input))

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 168.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        fullLine("hero") { Hero() }
        fullLine("input") {
            InputCard(
                value = state.input,
                loading = state.loading,
                onValueChange = viewModel::onInputChange,
                onSubmit = viewModel::fetch,
                onClear = viewModel::clear,
            )
        }
        if (state.input.isBlank() || instagramTarget != null || state.error == Reason.INSTAGRAM_BROWSER_IMPORT) {
            fullLine("instagram-browser") {
                OutlinedButton(
                    onClick = { instagramLogin.launch(InstagramLoginActivity.intent(context, instagramTarget)) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(when (instagramTarget?.kind) {
                        null -> R.string.instagram_browser_title
                        "story", "highlight" -> R.string.instagram_browser_open_this_story
                        "profile" -> R.string.instagram_browser_open_this_profile
                        else -> R.string.instagram_browser_open_this_post
                    }))
                }
            }
        }

        when {
            state.loading -> loadingSkeleton()
            state.error != null -> fullLine("error") {
                ErrorCard(
                    reason = state.error!!,
                    detail = state.errorDetail,
                    onRetry = viewModel::fetch,
                )
            }
            state.post != null -> {
                val post = state.post!!
                fullLine("post-header") {
                    PostHeader(post, state.downloads, state.fromInstagramBrowser, onDownloadAll = viewModel::downloadAll)
                }
                itemsIndexed(post.items, key = { i, item -> "media-$i-${item.thumbnailUrl.hashCode()}" }) { index, item ->
                    MediaCard(
                        item = item,
                        index = index,
                        total = post.items.size,
                        state = state.downloads[item.url] ?: DownloadState.Idle,
                        fromInstagramBrowser = state.fromInstagramBrowser,
                        copying = item.url in state.copying,
                        onDownload = { viewModel.download(item) },
                        onCopy = { viewModel.copy(item) },
                        onPreview = { preview = item },
                    )
                }
            }
            else -> fullLine("how-to") { HowToCard() }
        }
        fullLine("bottom-space") { Spacer(Modifier.height(8.dp)) }
    }

    preview?.let { item -> PreviewDialog(item, state.fromInstagramBrowser) { preview = null } }
}

private fun LazyGridScope.fullLine(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

// ---------------------------------------------------------------------------- cabeçalho

@Composable
private fun Hero() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
        BrandMark(size = 52.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            GradientText(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(R.string.home_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------------------- entrada

@Composable
private fun InputCard(
    value: String,
    loading: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.home_input_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.home_input_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                placeholder = { Text(stringResource(R.string.home_input_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                trailingIcon = {
                    if (value.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_clear))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSubmit() }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!text.isNullOrBlank()) {
                                onValueChange(text.trim())
                                focus.clearFocus()
                                onSubmit()
                            }
                        }
                    },
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_paste))
                }
                GradientButton(
                    text = stringResource(if (loading) R.string.home_searching else R.string.action_search),
                    onClick = { focus.clearFocus(); onSubmit() },
                    enabled = !loading && value.isNotBlank(),
                    icon = Icons.Rounded.Search,
                    modifier = Modifier.weight(1f),
                    trailing = if (loading) {
                        { CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp) }
                    } else null,
                )
            }
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SupportChip(Icons.Rounded.Image, R.string.chip_photos)
                SupportChip(Icons.Rounded.Movie, R.string.chip_reels)
                SupportChip(Icons.Rounded.Videocam, R.string.chip_videos)
                SupportChip(Icons.Rounded.Collections, R.string.chip_carousel)
            }
        }
    }
}

@Composable
private fun SupportChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: Int) {
    AssistChip(
        onClick = {},
        label = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null, Modifier.size(AssistChipDefaults.IconSize)) },
        shape = CircleShape,
    )
}

// ---------------------------------------------------------------------------- estados

@Composable
private fun HowToCard() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.howto_title), style = MaterialTheme.typography.titleMedium)
            Step(1, R.string.howto_step1)
            Step(2, R.string.howto_step2)
            Step(3, R.string.howto_step3)
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.howto_share_tip), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Step(number: Int, text: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(Brand.gradient),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(14.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ErrorCard(reason: Reason, detail: String?, onRetry: () -> Unit) {
    val (title, body) = when (reason) {
        Reason.INVALID_LINK -> R.string.err_invalid_title to R.string.err_invalid_body
        Reason.STORY_UNSUPPORTED -> R.string.err_story_title to R.string.err_story_body
        Reason.NOT_FOUND -> R.string.err_notfound_title to R.string.err_notfound_body
        Reason.PRIVATE -> R.string.err_private_title to R.string.err_private_body
        Reason.INSTAGRAM_BROWSER_IMPORT -> R.string.instagram_browser_invalid_title to R.string.instagram_browser_invalid_body
        Reason.RATE_LIMITED -> R.string.err_ratelimit_title to R.string.err_ratelimit_body
        Reason.NETWORK -> R.string.err_network_title to R.string.err_network_body
        Reason.PARSE -> R.string.err_parse_title to R.string.err_parse_body
        Reason.TIKTOK_PRIVATE -> R.string.err_tiktok_private_title to R.string.err_tiktok_private_body
        Reason.X_UNAVAILABLE -> R.string.err_x_unavailable_title to R.string.err_x_unavailable_body
        Reason.NO_MEDIA -> R.string.err_no_media_title to R.string.err_no_media_body
    }
    val retryable = reason == Reason.NETWORK || reason == Reason.RATE_LIMITED || reason == Reason.PARSE ||
        reason == Reason.PRIVATE
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(detail, style = br.com.antoniorafael.instatheft.ui.theme.MonoStyle, modifier = Modifier.alpha(0.7f))
                }
                if (retryable) {
                    TextButton(onClick = onRetry, contentPadding = PaddingValues(0.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_retry))
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.loadingSkeleton() {
    fullLine("skeleton-header") { Shimmer(Modifier.fillMaxWidth().height(88.dp)) }
    items(4, key = { "skeleton-$it" }) { Shimmer(Modifier.fillMaxWidth().aspectRatio(0.8f)) }
}

@Composable
private fun Shimmer(modifier: Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "alpha",
    )
    Box(
        modifier
            .clip(MaterialTheme.shapes.large)
            .alpha(alpha)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    )
}

// ---------------------------------------------------------------------------- resultado

@Composable
private fun PostHeader(
    post: InstagramPost,
    downloads: Map<String, DownloadState>,
    fromInstagramBrowser: Boolean,
    onDownloadAll: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var expanded by remember(post.shortcode) { mutableStateOf(false) }
    val allDone = post.items.all { downloads[it.url] is DownloadState.Done }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Brand.gradient)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = post.ownerAvatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(42.dp).clip(CircleShape),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        post.ownerUsername?.let { "@$it" } ?: stringResource(
                            if (fromInstagramBrowser) R.string.instagram_browser_imported else R.string.post_unknown_owner,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        pluralCount(post),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { uriHandler.openUri(post.permalink) }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = stringResource(
                            when (post.platform) {
                                br.com.antoniorafael.instatheft.data.Platform.TIKTOK -> R.string.action_open_tiktok
                                br.com.antoniorafael.instatheft.data.Platform.X -> R.string.action_open_x
                                br.com.antoniorafael.instatheft.data.Platform.INSTAGRAM -> R.string.action_open_instagram
                            },
                        ),
                    )
                }
            }
            if (!post.caption.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    post.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { expanded = !expanded },
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                GradientButton(
                    text = stringResource(
                        if (allDone) R.string.post_all_saved else R.string.post_download_all,
                        post.items.size,
                    ),
                    onClick = onDownloadAll,
                    enabled = !allDone,
                    icon = if (allDone) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                    modifier = Modifier.weight(1f),
                )
                AnimatedVisibility(!post.caption.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("caption", post.caption))) }
                        },
                        modifier = Modifier.height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_copy_caption))
                    }
                }
            }
        }
    }
}

@Composable
private fun pluralCount(post: InstagramPost): String {
    val videos = post.items.count { it.isVideo }
    val audios = post.items.count { it.isAudio }
    val photos = post.items.size - videos - audios
    val parts = buildList {
        if (photos > 0) add(androidx.compose.ui.res.pluralStringResource(R.plurals.count_photos, photos, photos))
        if (videos > 0) add(androidx.compose.ui.res.pluralStringResource(R.plurals.count_videos, videos, videos))
        if (audios > 0) add(androidx.compose.ui.res.pluralStringResource(R.plurals.count_audios, audios, audios))
    }
    return parts.joinToString(" · ")
}

@Composable
private fun MediaCard(
    item: MediaItem,
    index: Int,
    total: Int,
    state: DownloadState,
    fromInstagramBrowser: Boolean,
    copying: Boolean,
    onDownload: () -> Unit,
    onCopy: () -> Unit,
    onPreview: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.8f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClick = onPreview),
            ) {
                AsyncImage(
                    model = mediaPreviewModel(item.thumbnailUrl, fromInstagramBrowser),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // gradiente para legibilidade dos selos
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.45f), 0.35f to Color.Transparent)),
                )
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(
                        text = stringResource(
                            when {
                                item.isVideo -> R.string.badge_video
                                item.isAudio -> R.string.badge_audio
                                else -> R.string.badge_photo
                            },
                        ),
                        icon = when {
                            item.isVideo -> Icons.Rounded.Videocam
                            item.isAudio -> Icons.Rounded.MusicNote
                            else -> Icons.Rounded.Image
                        },
                    )
                    if (total > 1) Pill(text = "${index + 1}/$total")
                }
                if (item.isVideo || item.isAudio) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (item.isAudio) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
            DownloadAction(state, onDownload)
            if (!item.isAudio) {
                TextButton(
                    onClick = onCopy,
                    enabled = !copying,
                    modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                ) {
                    if (copying) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_copy))
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun DownloadAction(state: DownloadState, onDownload: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(10.dp)) {
        when (state) {
            is DownloadState.Running, DownloadState.Queued -> {
                val progress = (state as? DownloadState.Running)?.progress
                Column(Modifier.fillMaxWidth().height(44.dp), verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (progress == null) stringResource(R.string.dl_queued) else "${(progress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (progress == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                    } else {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().clip(CircleShape))
                    }
                }
            }
            DownloadState.Done -> FilledTonalButton(
                onClick = onDownload,
                enabled = false,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.dl_saved))
            }
            DownloadState.Failed -> OutlinedButton(
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_retry))
            }
            DownloadState.Idle -> FilledTonalButton(
                onClick = onDownload,
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_download))
            }
        }
    }
}

@Composable
private fun PreviewDialog(item: MediaItem, fromInstagramBrowser: Boolean, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = mediaPreviewModel(item.thumbnailUrl, fromInstagramBrowser),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close), tint = Color.White)
            }
        }
    }
}

@Composable
private fun mediaPreviewModel(url: String, fromInstagramBrowser: Boolean): Any {
    if (!fromInstagramBrowser) return url
    val context = LocalContext.current
    return remember(context, url) {
        ImageRequest.Builder(context).data(url)
            .diskCachePolicy(CachePolicy.DISABLED)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
    }
}
