package io.github.sonothamin.qiyam

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/** A length of time: "1h 16m" in English, 1:16 in the other languages' own digits. */
fun span(minutes: Long): String = if (Lang.code == "en") {
    if (minutes >= 60) tr("{0}h {1}m", minutes / 60, minutes % 60) else tr("{0}m", minutes)
} else Lang.digits("${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}")

/** The app's Text: Material's, with numbers written in the chosen language's digits. */
@Composable
fun Text(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
         fontFamily: FontFamily? = null, fontWeight: FontWeight? = null, textAlign: TextAlign? = null,
         overflow: TextOverflow = TextOverflow.Clip, maxLines: Int = Int.MAX_VALUE,
         style: TextStyle = LocalTextStyle.current) =
    androidx.compose.material3.Text(Lang.digits(text), modifier, color = color, fontFamily = fontFamily,
        fontWeight = fontWeight, textAlign = textAlign, overflow = overflow, maxLines = maxLines, style = style)
