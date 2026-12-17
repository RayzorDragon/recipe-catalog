package io.github.rayzordragon.recipecatalog.account

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.rayzordragon.recipecatalog.designsystem.spacing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recipecatalog.app.shared.generated.resources.Res
import recipecatalog.app.shared.generated.resources.account_placeholder
import recipecatalog.app.shared.generated.resources.account_title
import recipecatalog.app.shared.generated.resources.ic_arrow_back
import recipecatalog.app.shared.generated.resources.navigate_back

/**
 * The signed-in user's account. For now only a placeholder: sign-in, and the
 * buttons for it, arrive with RC-33.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.account_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.navigate_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Text(
            stringResource(Res.string.account_placeholder),
            Modifier.fillMaxSize().padding(padding).padding(MaterialTheme.spacing.medium),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
