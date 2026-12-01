package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActionBinding
import com.example.model.EmaaAction
import com.example.model.EmaaIconType
import com.example.model.InstalledAppInfo
import com.example.ui.icons.EmaaIcon
import com.example.ui.theme.LocalLiquidColors
import kotlin.math.roundToInt

private enum class PickerSubMode {
    ACTIONS,
    APP_PICKER,
    TAP_POINT,
    SWIPE_POINT
}

/**
 * Reusable iOS Liquid Glass action picker supporting every action,
 * plus installed app chooser (OPEN_APP) and interactive screen-coordinate picker (TAP_POINT / SWIPE_POINT).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionBindingPickerSheet(
    title: String,
    currentBinding: ActionBinding,
    installedApps: List<InstalledAppInfo>,
    onSelectBinding: (ActionBinding) -> Unit,
    onDismiss: () -> Unit
) {
    val liquid = LocalLiquidColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var subMode by remember { mutableStateOf(PickerSubMode.ACTIONS) }
    var appQuery by remember { mutableStateOf("") }

    var startX by remember { mutableFloatStateOf(currentBinding.startX) }
    var startY by remember { mutableFloatStateOf(currentBinding.startY) }
    var endX by remember { mutableFloatStateOf(currentBinding.endX) }
    var endY by remember { mutableFloatStateOf(currentBinding.endY) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = liquid.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when (subMode) {
                        PickerSubMode.ACTIONS -> title
                        PickerSubMode.APP_PICKER -> stringResource(R.string.creator_pick_app)
                        PickerSubMode.TAP_POINT -> stringResource(R.string.creator_pick_point)
                        PickerSubMode.SWIPE_POINT -> stringResource(R.string.creator_pick_swipe)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (subMode != PickerSubMode.ACTIONS) {
                    TextButton(onClick = { subMode = PickerSubMode.ACTIONS }) {
                        Text(stringResource(R.string.back), color = liquid.accentPrimary)
                    }
                }
            }

            when (subMode) {
                PickerSubMode.ACTIONS -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(EmaaAction.entries) { action ->
                            val selected = action == currentBinding.action
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (selected) liquid.accentPrimary.copy(alpha = 0.16f)
                                        else liquid.glassFill
                                    )
                                    .border(
                                        0.75.dp,
                                        if (selected) liquid.accentPrimary else liquid.hairlineBorder,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        when (action) {
                                            EmaaAction.OPEN_APP -> subMode = PickerSubMode.APP_PICKER
                                            EmaaAction.TAP_POINT -> subMode = PickerSubMode.TAP_POINT
                                            EmaaAction.SWIPE_POINT -> subMode = PickerSubMode.SWIPE_POINT
                                            else -> {
                                                onSelectBinding(ActionBinding(action))
                                                onDismiss()
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                                    .testTag("action_option_${action.name.lowercase()}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(liquid.accentPrimary.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    EmaaIcon(
                                        type = action.icon,
                                        size = 20.dp,
                                        tint = if (selected) liquid.accentPrimary else liquid.textPrimary
                                    )
                                }
                                Text(
                                    text = stringResource(action.labelRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) liquid.accentPrimary else liquid.textPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    EmaaIcon(
                                        type = EmaaIconType.CHECK,
                                        size = 18.dp,
                                        tint = liquid.accentPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                PickerSubMode.APP_PICKER -> {
                    val filtered = remember(installedApps, appQuery) {
                        if (appQuery.isBlank()) installedApps
                        else installedApps.filter {
                            it.appName.contains(appQuery, ignoreCase = true) ||
                                it.packageName.contains(appQuery, ignoreCase = true)
                        }
                    }

                    OutlinedTextField(
                        value = appQuery,
                        onValueChange = { appQuery = it },
                        placeholder = { Text(stringResource(R.string.settings_app_search_hint)) },
                        leadingIcon = { EmaaIcon(EmaaIconType.SEARCH, size = 18.dp, tint = liquid.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = liquid.accentPrimary,
                            unfocusedBorderColor = liquid.hairlineBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(liquid.glassFill)
                                    .border(0.75.dp, liquid.hairlineBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSelectBinding(
                                            ActionBinding(
                                                action = EmaaAction.OPEN_APP,
                                                targetPackageName = app.packageName,
                                                targetAppName = app.appName
                                            )
                                        )
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                EmaaIcon(EmaaIconType.OPEN_APP, size = 18.dp, tint = liquid.accentPrimary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = liquid.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                PickerSubMode.TAP_POINT, PickerSubMode.SWIPE_POINT -> {
                    val isSwipe = subMode == PickerSubMode.SWIPE_POINT
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp)
                            .aspectRatio(0.58f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(liquid.glassFillStrong)
                            .border(1.dp, liquid.accentPrimary.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                            .pointerInput(isSwipe) {
                                if (!isSwipe) {
                                    detectTapGestures { offset ->
                                        startX = (offset.x / size.width).coerceIn(0.05f, 0.95f)
                                        startY = (offset.y / size.height).coerceIn(0.05f, 0.95f)
                                    }
                                } else {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            startX = (offset.x / size.width).coerceIn(0.05f, 0.95f)
                                            startY = (offset.y / size.height).coerceIn(0.05f, 0.95f)
                                            endX = startX
                                            endY = startY
                                        },
                                        onDrag = { change, _ ->
                                            endX = (change.position.x / size.width).coerceIn(0.05f, 0.95f)
                                            endY = (change.position.y / size.height).coerceIn(0.05f, 0.95f)
                                        }
                                    )
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subtle screen grid
                            val gridColor = liquid.hairlineBorder
                            for (i in 1..3) {
                                drawLine(gridColor, Offset(size.width * i / 4f, 0f), Offset(size.width * i / 4f, size.height), 1f)
                                drawLine(gridColor, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), 1f)
                            }
                            val pStart = Offset(startX * size.width, startY * size.height)
                            if (isSwipe) {
                                val pEnd = Offset(endX * size.width, endY * size.height)
                                drawLine(
                                    brush = Brush.linearGradient(listOf(liquid.accentPrimary, liquid.accentViolet)),
                                    start = pStart,
                                    end = pEnd,
                                    strokeWidth = 4.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawCircle(liquid.accentViolet, 10.dp.toPx(), pEnd)
                            }
                            drawCircle(liquid.accentPrimary.copy(alpha = 0.25f), 20.dp.toPx(), pStart)
                            drawCircle(liquid.accentPrimary, 9.dp.toPx(), pStart)
                        }
                    }

                    Text(
                        text = if (isSwipe) {
                            stringResource(
                                R.string.creator_swipe_selected,
                                (startX * 100).roundToInt(),
                                (startY * 100).roundToInt(),
                                (endX * 100).roundToInt(),
                                (endY * 100).roundToInt()
                            )
                        } else {
                            stringResource(
                                R.string.creator_point_selected,
                                (startX * 100).roundToInt(),
                                (startY * 100).roundToInt()
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = liquid.textSecondary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )

                    Button(
                        onClick = {
                            onSelectBinding(
                                ActionBinding(
                                    action = if (isSwipe) EmaaAction.SWIPE_POINT else EmaaAction.TAP_POINT,
                                    startX = startX,
                                    startY = startY,
                                    endX = endX,
                                    endY = endY
                                )
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = liquid.accentPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun formatBindingLabel(binding: ActionBinding): String {
    val base = stringResource(binding.action.labelRes)
    return when (binding.action) {
        EmaaAction.OPEN_APP -> if (!binding.targetAppName.isNullOrBlank()) "$base: ${binding.targetAppName}" else base
        else -> base
    }
}
