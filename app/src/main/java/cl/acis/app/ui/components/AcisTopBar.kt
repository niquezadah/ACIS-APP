package cl.acis.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cl.acis.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AcisTopBar(onBack: (() -> Unit)?) {
    TopAppBar(
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painterResource(R.drawable.acis_logo_clean),
                    contentDescription = "Logo ACIS",
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(4.dp))
                )
                Column {
                    Text(
                        "ACIS",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "SERVICIO EN TERRENO",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(
                    painterResource(R.drawable.ic_undo),
                    contentDescription = "Volver",
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color(0xFF103756),
            scrolledContainerColor = Color(0xFF103756),
            titleContentColor = Color.White,
            navigationIconContentColor = Color.White
        )
    )
}
