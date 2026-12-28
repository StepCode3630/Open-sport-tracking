package org.ssmap.design.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import org.ssmap.*
import org.ssmap.design.components.Heading
import org.ssmap.design.preview.ComponentPreview
import org.ssmap.design.preview.DesignPreview
import org.ssmap.design.preview.Samples
import org.ssmap.design.theme.Spacing

@Composable
private fun ProfileHeader(identity: ProfileIdentity, photo: ProfilePhoto?, photoReady: Boolean, openPhoto: () -> Unit, edit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.page), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = openPhoto, enabled = photoReady, modifier = Modifier.size(76.dp)) {
            val label = stringResource(R.string.profile_photo_open)
            ProfilePicture(photo, Modifier.fillMaxSize().clip(CircleShape)
                .semantics { contentDescription = label })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            val name = listOf(identity.firstName, identity.lastName).filter(String::isNotBlank).joinToString(" ")
            if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.headlineSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (identity.nickname.isNotEmpty()) Text(identity.nickname, style = MaterialTheme.typography.titleSmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (identity.biography.isNotEmpty()) Text(identity.biography, style = MaterialTheme.typography.bodyMedium,
                maxLines = 4, overflow = TextOverflow.Ellipsis)
            if (name.isEmpty() && identity.nickname.isEmpty() && identity.biography.isEmpty()) {
                TextButton(onClick = edit) {
                    Icon(painterResource(R.drawable.ic_edit), null)
                    Text(stringResource(R.string.profile_identity), Modifier.padding(start = 8.dp))
                }
            }
        }

    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileTop(identity: ProfileIdentity, photo: ProfilePhoto?, photoReady: Boolean,
    onAssistant: () -> Unit, settingsAction: () -> Unit, openPhoto: () -> Unit, edit: () -> Unit) {
    TopAppBar(
        title = { Heading(stringResource(R.string.tab_profile)) },
        actions = {
            IconButton(onClick = onAssistant) {
                Icon(painterResource(R.drawable.ic_sparkles), stringResource(R.string.ai_assistant))
            }
            IconButton(onClick = settingsAction) {
                Icon(painterResource(R.drawable.ic_gear), stringResource(R.string.settings))
            }
        },
        windowInsets = WindowInsets(0),
    )
    ProfileHeader(identity, photo, photoReady, openPhoto, edit)
}

@ComponentPreview
@Composable
private fun ProfileHeaderPreview() = DesignPreview {
    Column { ProfileTop(Samples.identity, null, true, {}, {}, {}, {}) }
}

@ComponentPreview
@Composable
private fun EmptyProfilePreview() = DesignPreview {
    ProfileHeader(Samples.identity.copy(firstName = "", lastName = "", nickname = "", biography = ""), null, true, {}, {})
}
