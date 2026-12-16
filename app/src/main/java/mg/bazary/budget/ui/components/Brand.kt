package mg.bazary.budget.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import mg.bazary.budget.R

/**
 * Wordmark horizontal Bazary (V2) : le B-symbole est intégré au mot.
 * Version claire ou sombre selon le thème système, comme [BazaryTheme].
 */
@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    val dark = isSystemInDarkTheme()
    Image(
        painter = painterResource(
            if (dark) R.drawable.ic_bazary_wordmark_sombre else R.drawable.ic_bazary_wordmark,
        ),
        contentDescription = "Bazary",
        modifier = modifier,
    )
}
