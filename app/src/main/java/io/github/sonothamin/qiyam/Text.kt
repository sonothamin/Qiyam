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

/** The app's Text: Material's, with numbers written in the chosen language's digits. */
@Composable
fun Text(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
         fontFamily: FontFamily? = null, fontWeight: FontWeight? = null, textAlign: TextAlign? = null,
         overflow: TextOverflow = TextOverflow.Clip, maxLines: Int = Int.MAX_VALUE,
         style: TextStyle = LocalTextStyle.current) =
    androidx.compose.material3.Text(Lang.digits(text), modifier, color = color, fontFamily = fontFamily,
        fontWeight = fontWeight, textAlign = textAlign, overflow = overflow, maxLines = maxLines, style = style)
