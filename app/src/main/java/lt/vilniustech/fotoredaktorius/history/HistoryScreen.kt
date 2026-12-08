package lt.vilniustech.fotoredaktorius.history

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import lt.vilniustech.fotoredaktorius.PhotoViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * ============================================================================
 *  HistoryScreen.kt – IŠSAUGOTŲ NUOTRAUKŲ ISTORIJA (papildomas balas)
 * ============================================================================
 *  Tinklelis su visomis išsaugotomis nuotraukomis (iš galerijos, per Coil).
 *  ★ – pažymėti kaip patikusią. Filtras „Visos / Patikusios“.
 *  Paspaudus nuotrauką – ji atidaroma redaktoriuje.
 * ============================================================================
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: PhotoViewModel, onBack: () -> Unit) {
    var onlyFavorites by rememberSaveable { mutableStateOf(false) }
    val items = if (onlyFavorites) vm.history.filter { it.favorite } else vm.history
    val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Nuotraukų istorija") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Atgal")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // FILTRAS: visos arba tik patikusios
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 12.dp)) {
                FilterChip(
                    selected = !onlyFavorites,
                    onClick = { onlyFavorites = false },
                    label = { Text("Visos (${vm.history.size})") },
                )
                FilterChip(
                    selected = onlyFavorites,
                    onClick = { onlyFavorites = true },
                    label = { Text("Patikusios (${vm.history.count { it.favorite }})") },
                    leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
                )
            }

            if (items.isEmpty()) {
                Text(
                    if (onlyFavorites) "Pažymėtų nuotraukų nėra" else "Dar nėra išsaugotų nuotraukų",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }

            // TINKLELIS su nuotraukomis
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 110.dp),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.uri }) { item ->
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.openFromHistory(item) },
                    ) {
                        // Coil užkrauna nuotrauką iš galerijos pagal jos nuorodą (Uri)
                        AsyncImage(
                            model = Uri.parse(item.uri),
                            contentDescription = "Nuotrauka",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // ★ – patinka
                        IconButton(onClick = { vm.toggleFavorite(item) }, modifier = Modifier.align(Alignment.TopEnd)) {
                            Icon(
                                if (item.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                                contentDescription = if (item.favorite) "Nebepatinka" else "Patinka",
                                tint = if (item.favorite) Color(0xFFFFD54F) else Color.White,
                            )
                        }
                        Text(
                            dateFormat.format(Date(item.time)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(4.dp),
                        )
                    }
                }
            }
        }
    }
}
