package io.github.rayzordragon.recipecatalog.designsystem

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.designsystem.generated.resources.Res
import recipecatalog.app.designsystem.generated.resources.ic_arrow_back
import recipecatalog.app.designsystem.generated.resources.navigate_back

/** The arrow at the start of a screen's top bar that leaves the screen. */
@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = stringResource(Res.string.navigate_back))
    }
}
