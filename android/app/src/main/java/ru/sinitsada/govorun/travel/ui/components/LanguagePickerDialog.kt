package ru.sinitsada.govorun.travel.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ru.sinitsada.govorun.travel.model.UiLanguage
import ru.sinitsada.govorun.travel.ui.theme.TravelChinaCrimson
import ru.sinitsada.govorun.travel.ui.theme.TravelJadeGreen
import ru.sinitsada.govorun.travel.ui.theme.TravelOceanBlue

/**
 * First-launch modal dialog letting the user pick the UI language:
 * Russian / English / Chinese. Shown once until selected.
 */
@Composable
fun LanguagePickerDialog(
    onSelectLanguage: (UiLanguage) -> Unit
) {
    Dialog(
        onDismissRequest = { /* Mandatory on first launch so user picks a UI language */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(38.dp)
                )
                Text(
                    text = "Выберите язык\nChoose language · 选择语言",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "RU ↔ ZH offline translator",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(2.dp))

                LanguageOptionButton(
                    label = "Русский",
                    sublabel = "Язык интерфейса",
                    containerColor = TravelOceanBlue,
                    onClick = { onSelectLanguage(UiLanguage.RU) }
                )
                LanguageOptionButton(
                    label = "English",
                    sublabel = "App interface language",
                    containerColor = TravelJadeGreen,
                    onClick = { onSelectLanguage(UiLanguage.EN) }
                )
                LanguageOptionButton(
                    label = "中文",
                    sublabel = "简体中文界面",
                    containerColor = TravelChinaCrimson,
                    onClick = { onSelectLanguage(UiLanguage.ZH) }
                )

                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Можно изменить в настройках · Change anytime · 可在设置中随时更改",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LanguageOptionButton(
    label: String,
    sublabel: String,
    containerColor: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = Color.White
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = sublabel,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}
