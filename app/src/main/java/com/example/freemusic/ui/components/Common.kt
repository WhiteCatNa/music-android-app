package com.example.freemusic.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freemusic.ui.theme.LocalNeonPalette
import com.example.freemusic.ui.util.screenContentMaxWidth
import com.example.freemusic.ui.util.screenHorizontalPadding

@Composable
fun ResponsiveLazyColumn(
    gradient: Brush,
    modifier: Modifier = Modifier,
    listModifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = 24.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(16.dp),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: LazyListScope.() -> Unit,
) {
    Box(
        modifier =
        modifier
            .fillMaxSize()
            .background(gradient),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier =
            listModifier
                .widthIn(max = screenContentMaxWidth())
                .fillMaxSize()
                .padding(horizontal = screenHorizontalPadding()),
            contentPadding = contentPadding,
            horizontalAlignment = horizontalAlignment,
            verticalArrangement = verticalArrangement,
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text, style = MaterialTheme.typography.titleLarge)
        Text(
            subtitle,
            color = LocalNeonPalette.current.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String, modifier: Modifier = Modifier, showSpinner: Boolean = false) {
    val palette = LocalNeonPalette.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, palette.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = palette.accentMint,
                )
                Spacer(Modifier.width(14.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(subtitle, color = palette.textSecondary)
            }
        }
    }
}

@Composable
fun PermissionCard(title: String, body: String, buttonText: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, palette.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body, color = palette.textSecondary)
            Button(
                onClick = onClick,
                colors =
                ButtonDefaults.buttonColors(
                    containerColor = palette.accentMint,
                    contentColor = Color.Black,
                ),
            ) {
                Text(buttonText)
            }
        }
    }
}

@Composable
fun SearchField(
    query: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector = Icons.Default.Search,
    trailing: @Composable (() -> Unit)? = null,
) {
    val palette = LocalNeonPalette.current
    TextField(
        value = query,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(leadingIcon, contentDescription = null) },
        trailingIcon = trailing,
        singleLine = true,
        colors =
        TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedPlaceholderColor = palette.textSecondary,
            unfocusedPlaceholderColor = palette.textSecondary,
            focusedLeadingIconColor = palette.accentMint,
            unfocusedLeadingIconColor = palette.textSecondary,
        ),
    )
}

@Composable
fun MetaChip(text: String, icon: ImageVector, modifier: Modifier = Modifier) {
    val palette = LocalNeonPalette.current
    Row(
        modifier =
        modifier
            .background(palette.surfaceMuted, RoundedCornerShape(999.dp))
            .border(1.dp, palette.outline, RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = palette.textSecondary)
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StatsRow(
    firstLabel: String,
    firstValue: String,
    secondLabel: String,
    secondValue: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalNeonPalette.current
    val firstAccent = listOf(palette.accentMint, palette.accentSky)
    val secondAccent = listOf(palette.accentPink, palette.accentGold)

    if (compact) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(firstLabel, firstValue, Modifier.fillMaxWidth(), firstAccent)
            StatCard(secondLabel, secondValue, Modifier.fillMaxWidth(), secondAccent)
        }
    } else {
        Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(firstLabel, firstValue, Modifier.weight(1f), firstAccent)
            StatCard(secondLabel, secondValue, Modifier.weight(1f), secondAccent)
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier, accent: List<Color>) {
    val palette = LocalNeonPalette.current
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.outline),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 纯装饰图形，对读屏用户隐藏，数值与标题由下方文本表达。
            Canvas(
                modifier =
                Modifier
                    .size(width = 42.dp, height = 28.dp)
                    .clearAndSetSemantics { },
            ) {
                drawCircle(accent.first(), radius = 14.dp.toPx(), center = Offset(15.dp.toPx(), 14.dp.toPx()))
                drawCircle(accent.last(), radius = 14.dp.toPx(), center = Offset(27.dp.toPx(), 14.dp.toPx()))
            }
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(title, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}
