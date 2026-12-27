package eu.kanade.presentation.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.widget.Mod69AppIconPicture
import eu.kanade.tachiyomi.util.system.Mod69AppIcon

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LogoHeader() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // KMK -->
        Mod69AppIconPicture(
            choice = remember { Mod69AppIcon.current() },
            modifier = Modifier
                .padding(vertical = 24.dp)
                .size(112.dp)
                .clip(MaterialShapes.Cookie12Sided.toShape()),
            zoom = 1.35f,
        )
        // KMK <--
    }
}
