package com.bloodtv.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The channel list over a playing picture. It opens on [current] and keeps the remote's focus until it closes. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun MiniGuide(
    channels: List<Channel>,
    current: Channel,
    nowTitle: (Channel) -> String?,
    onPick: (Channel) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val playing = remember(channels, current.url) { channels.indexOfFirst { it.url == current.url } }
    // An episode isn't in the list, which then opens at the top.
    val startAt = remember { playing.coerceAtLeast(0) }
    val listState = rememberLazyListState((startAt - 3).coerceAtLeast(0))
    val start = remember { FocusRequester() }
    var started by remember { mutableStateOf(false) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .padding(24.dp)
            .width(340.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xE612151E))
            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("mini-guide")
    ) {
        Text(words(R.string.channels), color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { exit = { FocusRequester.Cancel } }
                .focusGroup()
        ) {
            itemsIndexed(channels) { i, channel ->
                if (i == startAt) {
                    LaunchedEffect(Unit) {
                        if (!started) {
                            started = true
                            start.requestFocus()
                        }
                    }
                }
                MiniGuideRow(
                    number = i + 1,
                    channel = channel,
                    now = nowTitle(channel),
                    playing = i == playing,
                    onClick = { onPick(channel) },
                    modifier = if (i == startAt) Modifier.focusRequester(start) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun MiniGuideRow(
    number: Int,
    channel: Channel,
    now: String?,
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (focused) BgCardFocused else if (playing) CrimsonSoft else Color.Transparent)
            .border(2.dp, if (focused) Crimson else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .semantics { selected = playing }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text("$number", color = if (playing) Crimson else TextMuted, fontSize = 12.sp, modifier = Modifier.width(44.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (now != null) {
                Text(
                    text = words(R.string.now_playing, now),
                    color = TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
